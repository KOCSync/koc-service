package com.influencer.koc.infra.social;

import com.influencer.koc.core.application.port.out.PlatformApiPort;
import com.influencer.koc.core.domain.model.PlatformType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;

/**
 * Gọi Facebook Graph API (Meta) — User Token scope {@code user_posts}:
 * KOC KHÔNG cần Facebook Page/Business, chỉ login Facebook để cấp quyền đọc bài.
 *
 * <ul>
 *   <li>OAuth: dialog + access_token (chỉ code→token, không PKCE).</li>
 *   <li>Token hết hạn: fb_exchange_token (long-lived ~60 ngày).</li>
 *   <li>Metrics: Graph API không trả follower của user cá nhân → followerCount
 *       null, engagement để KOC thay bằng OAuth Facebook Page (tương lai).</li>
 *   <li>Verify bài: {@code /me/posts} (user_posts) tìm id bài + message.</li>
 * </ul>
 */
@Component
public class FacebookGraphApiClient implements PlatformApiPort {

    private static final int MAX_PAGES = 20;
    private static final int PAGE_SIZE = 100;

    private final FacebookOAuthProperties properties;
    private final RestClient restClient;

    public FacebookGraphApiClient(FacebookOAuthProperties properties) {
        this.properties = properties;
        this.restClient = RestClient.create();
    }

    @Override
    public PlatformType platform() {
        return PlatformType.FACEBOOK;
    }

    @Override
    public String buildAuthUrl(String state, String codeChallenge) {
        return properties.authUrl()
                + "?client_id=" + properties.clientId()
                + "&redirect_uri=" + MetaGraphSupport.encode(properties.redirectUri())
                + "&scope=public_profile,email,user_posts"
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
        // fb_exchange_token: đổi token cũ (60 ngày) lấy long-lived token mới.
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
            throw new IllegalStateException("Không lấy được access_token từ Facebook: " + response);
        }
        Long expires = MetaGraphSupport.toLong(response.get("expires_in"));
        return new PlatformToken(accessToken, null, expires);
    }

    @Override
    @SuppressWarnings("unchecked")
    public PlatformUserInfo fetchUserInfo(String accessToken) {
        // user_posts: chỉ public_profile (id, name) — không có follower_count user cá nhân.
        Map<String, Object> user = restClient.get()
                .uri(properties.baseUrl() + "/me?fields=id,name")
                .header("Authorization", "Bearer " + accessToken)
                .retrieve()
                .body(Map.class);

        if (user == null || user.get("name") == null) {
            throw new IllegalStateException("Facebook không trả được user info: " + user);
        }
        return new PlatformUserInfo(String.valueOf(user.get("name")), null, null);
    }

    /**
     * BIZ-5 (multi-platform) — tìm bài theo id qua {@code /me/posts} (phân trang
     * tối đa MAX_PAGES). Facebook post không title; description = message,
     * hashtags bóc từ message.
     */
    @Override
    public PlatformVideoInfo fetchVideoInfo(String accessToken, String videoId) {
        String url = properties.baseUrl() + "/me/posts?fields=id,message&limit=" + PAGE_SIZE;
        for (int page = 0; page < MAX_PAGES; page++) {
            Map<String, Object> response = restClient.get()
                    .uri(url)
                    .header("Authorization", "Bearer " + accessToken)
                    .retrieve()
                    .body(Map.class);

            if (response == null) {
                throw new IllegalStateException("Facebook /me/posts trả về rỗng");
            }
            for (Map<String, Object> post : MetaGraphSupport.listOf(response.get("data"))) {
                if (videoId.equals(post.get("id"))) {
                    String message = post.get("message") == null ? null : post.get("message").toString();
                    return new PlatformVideoInfo(videoId, true, null, message,
                            MetaGraphSupport.extractHashtags(message));
                }
            }
            String next = response.get("paging") instanceof Map<?, ?> paging
                    && paging.get("next") != null ? paging.get("next").toString() : null;
            if (next == null) {
                return new PlatformVideoInfo(videoId, false, null, null, List.of());
            }
            url = next;
        }
        return new PlatformVideoInfo(videoId, false, null, null, List.of());
    }
}
