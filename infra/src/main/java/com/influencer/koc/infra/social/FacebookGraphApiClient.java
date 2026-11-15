package com.influencer.koc.infra.social;

import com.influencer.koc.core.application.port.out.PlatformApiPort;
import com.influencer.koc.core.domain.model.PlatformType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;

/**
 * Goi Facebook Graph API (Meta) — OAuth user token + Page token de lay
 * followers_count (yeu cau Facebook Page).
 *
 * <ul>
 *   <li>OAuth: dialog + access_token (chi code->token, khong PKCE).</li>
 *   <li>Token ngan han: fb_exchange_token (long-lived ~60 ngay).</li>
 *   <li>//me/accounts bang long-lived token → Page token (cung long-lived).</li>
 *   <li>Metrics: followers_count tu /{pageId}?fields=followers_count.</li>
 *   <li>Verify bai: {@code /me/posts} (user_posts) tim id bai + message.</li>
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
                + "&scope=public_profile,email,pages_show_list,pages_read_engagement"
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
    public PlatformToken exchangeForLongLivedToken(String accessToken) {
        return exchangeToken(properties.baseUrl()
                + "/oauth/access_token"
                + "?grant_type=fb_exchange_token"
                + "&client_id=" + properties.clientId()
                + "&client_secret=" + properties.clientSecret()
                + "&fb_exchange_token=" + accessToken);
    }

    @Override
    public PlatformToken refreshAccessToken(String refreshToken) {
        return exchangeForLongLivedToken(refreshToken);
    }

    private PlatformToken exchangeToken(String url) {
        Map<String, Object> response = restClient.get()
                .uri(url)
                .retrieve()
                .body(Map.class);

        if (response == null || !(response.get("access_token") instanceof String accessToken)
                || accessToken.isBlank()) {
            throw new IllegalStateException("Khong lay duoc access_token tu Facebook: " + response);
        }
        Long expires = MetaGraphSupport.toLong(response.get("expires_in"));
        return new PlatformToken(accessToken, null, expires);
    }

    @Override
    @SuppressWarnings("unchecked")
    public PlatformUserInfo fetchUserInfo(String accessToken) {
        // Lay user info (id, name)
        Map<String, Object> user = restClient.get()
                .uri(properties.baseUrl() + "/me?fields=id,name")
                .header("Authorization", "Bearer " + accessToken)
                .retrieve()
                .body(Map.class);

        if (user == null || user.get("name") == null) {
            throw new IllegalStateException("Facebook khong tra duoc user info: " + user);
        }
        String name = String.valueOf(user.get("name"));

        // Lay Page cua user de lay follower count
        Map<String, Object> accounts = restClient.get()
                .uri(properties.baseUrl() + "/me/accounts?fields=id,name,access_token")
                .header("Authorization", "Bearer " + accessToken)
                .retrieve()
                .body(Map.class);

        List<Map<String, Object>> pages = MetaGraphSupport.listOf(accounts.get("data"));
        if (pages.isEmpty()) {
            throw new IllegalStateException(
                    "Tai khoan Facebook khong co Page — can co Facebook Page de lay so lieu. "
                  + "Tao Page tai facebook.com/pages/create");
        }
        Map<String, Object> firstPage = pages.get(0);
        String pageToken = String.valueOf(firstPage.get("access_token"));
        String pageId = String.valueOf(firstPage.get("id"));

        Map<String, Object> pageInfo = restClient.get()
                .uri(properties.baseUrl() + "/" + pageId + "?fields=followers_count,name")
                .header("Authorization", "Bearer " + pageToken)
                .retrieve()
                .body(Map.class);

        Integer followers = pageInfo != null
                ? MetaGraphSupport.toInt(pageInfo.get("followers_count")) : null;

        String pageName = firstPage.get("name") != null
                ? String.valueOf(firstPage.get("name")) : name;
        return new PlatformUserInfo(pageName, followers, null);
    }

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
                throw new IllegalStateException("Facebook /me/posts tra ve rong");
            }
            for (Map<String, Object> post : MetaGraphSupport.listOf(response.get("data"))) {
                if (videoId.equals(post.get("id"))) {
                    String message = post.get("message") == null ? null : post.get("message").toString();
                    return new PlatformVideoInfo(videoId, true, null, message,
                            MetaGraphSupport.extractHashtags(message), null, null, null, null);
                }
            }
            String next = response.get("paging") instanceof Map<?, ?> paging
                    && paging.get("next") != null ? paging.get("next").toString() : null;
            if (next == null) {
                return new PlatformVideoInfo(videoId, false, null, null, List.of(), null, null, null, null);
            }
            url = next;
        }
        return new PlatformVideoInfo(videoId, false, null, null, List.of(), null, null, null, null);
    }
}