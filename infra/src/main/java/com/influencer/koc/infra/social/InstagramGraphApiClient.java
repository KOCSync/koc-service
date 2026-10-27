package com.influencer.koc.infra.social;

import com.influencer.koc.core.application.port.out.PlatformApiPort;
import com.influencer.koc.core.domain.model.PlatformType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;

/**
 * Gọi Instagram Graph API — chỉ hoạt động với **Instagram Business/Creator
 * Account** được link vào Facebook Page; xác thực đi qua Facebook Login
 * (Meta App) với scope Instagram.
 *
 * <ul>
 *   <li>OAuth + token: giống Facebook (dialog/access_token, long-lived).</li>
 *   <li>Metrics: {@code /me/accounts} → chọn Page có Instagram Business Account —
 *       username + followers_count từ IG.</li>
 *   <li>Verify bài: {@code /{ig-user-id}/media} (caption + permalink) tìm id bài —
 *       Instagram chỉ cho tìm theo media id (không phân trang full history):
 *       tối đa MAX_PAGES × PAGE_SIZE media gần nhất.</li>
 * </ul>
 */
@Component
public class InstagramGraphApiClient implements PlatformApiPort {

    private static final int MAX_PAGES = 20;
    private static final int PAGE_SIZE = 100;

    private final InstagramOAuthProperties properties;
    private final RestClient restClient;

    public InstagramGraphApiClient(InstagramOAuthProperties properties) {
        this.properties = properties;
        this.restClient = RestClient.create();
    }

    /** IG Business Account id + username (chọn page có IG linked) — stateless. */
    private record IgAccount(String id, String username) {
    }

    private IgAccount resolveIgAccount(String accessToken) {
        Map<String, Object> response = restClient.get()
                .uri(properties.baseUrl()
                        + "/me/accounts?fields=name,fan_count,instagram_business_account{username,followers_count}")
                .header("Authorization", "Bearer " + accessToken)
                .retrieve()
                .body(Map.class);

        if (response == null) {
            throw new IllegalStateException("Instagram/Facebook không trả được /me/accounts");
        }
        for (Map<String, Object> page : MetaGraphSupport.listOf(response.get("data"))) {
            Map<String, Object> igAccount = MetaGraphSupport.mapOf(page.get("instagram_business_account"));
            if (page.get("id") != null && igAccount != null && igAccount.get("username") != null) {
                return new IgAccount(page.get("id").toString(), igAccount.get("username").toString());
            }
        }
        throw new IllegalStateException(
                "Không tìm thấy Instagram Business Account nào được link vào Facebook Page của bạn");
    }

    @Override
    public PlatformType platform() {
        return PlatformType.INSTAGRAM;
    }

    @Override
    public String buildAuthUrl(String state, String codeChallenge) {
        return properties.authUrl()
                + "?client_id=" + properties.clientId()
                + "&redirect_uri=" + MetaGraphSupport.encode(properties.redirectUri())
                + "&scope=instagram_basic,instagram_manage_insights,pages_show_list,pages_read_engagement"
                + "&response_type=code"
                + "&state=" + state;
    }

    @Override
    public PlatformToken exchangeCode(String code, String codeVerifier) {
        return exchangeToken(properties.baseUrl()
                + "/oauth/access_token"
                + "?client_id=" + properties.clientId()
                + "&client_secret=" + properties.clientSecret()
                + "&redirect_uri=" + MetaGraphSupport.encode(properties.redirectUri())
                + "&code=" + code);
    }

    @Override
    public PlatformToken refreshAccessToken(String refreshToken) {
        return exchangeToken(properties.baseUrl()
                + "/oauth/access_token"
                + "?grant_type=fb_exchange_token"
                + "&client_id=" + properties.clientId()
                + "&client_secret=" + properties.clientSecret()
                + "&fb_exchange_token=" + refreshToken);
    }

    private PlatformToken exchangeToken(String url) {
        Map<String, Object> response = restClient.get()
                .uri(url)
                .retrieve()
                .body(Map.class);

        if (response == null || !(response.get("access_token") instanceof String accessToken)
                || accessToken.isBlank()) {
            throw new IllegalStateException("Không lấy được access_token từ Instagram/Facebook: " + response);
        }
        Long expires = MetaGraphSupport.toLong(response.get("expires_in"));
        return new PlatformToken(accessToken, null, expires);
    }

    /**
     * Lấy thông tin IG business account từ các Facebook Page của user.
     * Không có Page nào link Instagram Business → IllegalStateException
     * (KOC cần chuyển Creator + link Page trước khi OAuth).
     */
    @Override
    public PlatformUserInfo fetchUserInfo(String accessToken) {
        Map<String, Object> response = restClient.get()
                .uri(properties.baseUrl() + "/me/accounts?fields=name,fan_count,instagram_business_account{username,followers_count}")
                .header("Authorization", "Bearer " + accessToken)
                .retrieve()
                .body(Map.class);

        if (response == null) {
            throw new IllegalStateException("Instagram/Facebook không trả được /me/accounts");
        }
        for (Map<String, Object> page : MetaGraphSupport.listOf(response.get("data"))) {
            Map<String, Object> igAccount = MetaGraphSupport.mapOf(page.get("instagram_business_account"));
            if (igAccount == null || igAccount.get("username") == null) {
                continue;
            }
            Integer followers = igAccount.get("followers_count") instanceof Number n
                    ? n.intValue() : null;
            // likes_count không đi qua API này (null → engagementRate = 0).
            return new PlatformUserInfo(igAccount.get("username").toString(), followers, null);
        }
        throw new IllegalStateException(
                "Không tìm thấy Instagram Business Account nào được link vào Facebook Page của bạn");
    }

    /**
     * BIZ-5 (multi-platform) — tìm media theo id qua
     * {@code /{ig-user-id}/media} (caption + permalink). IG media không title,
     * description = caption.
     */
    @Override
    public PlatformVideoInfo fetchVideoInfo(String accessToken, String videoId) {
        String igId = resolveIgAccount(accessToken).id();
        String url = properties.baseUrl() + "/" + igId
                + "/media?fields=id,caption,permalink&limit=" + PAGE_SIZE;
        for (int page = 0; page < MAX_PAGES; page++) {
            Map<String, Object> response = restClient.get()
                    .uri(url)
                    .header("Authorization", "Bearer " + accessToken)
                    .retrieve()
                    .body(Map.class);

            if (response == null) {
                throw new IllegalStateException("Instagram /media trả về rỗng");
            }
            for (Map<String, Object> media : MetaGraphSupport.listOf(response.get("data"))) {
                if (videoId.equals(media.get("id"))) {
                    String caption = media.get("caption") == null ? null : media.get("caption").toString();
                    return new PlatformVideoInfo(videoId, true, null, caption,
                            MetaGraphSupport.extractHashtags(caption));
                }
            }
            String after = response.get("paging") instanceof Map<?, ?> paging
                    && paging.get("cursors") instanceof Map<?, ?> cursors
                    && cursors.get("after") != null ? cursors.get("after").toString() : null;
            if (after == null) {
                return new PlatformVideoInfo(videoId, false, null, null, List.of());
            }
            url = properties.baseUrl() + "/" + igId
                    + "/media?fields=id,caption,permalink&limit=" + PAGE_SIZE + "&after=" + after;
        }
        return new PlatformVideoInfo(videoId, false, null, null, List.of());
    }
}

