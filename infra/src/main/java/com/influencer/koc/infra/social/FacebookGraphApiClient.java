package com.influencer.koc.infra.social;

import com.influencer.koc.core.application.port.out.PlatformApiPort;
import com.influencer.koc.core.domain.model.PlatformType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;

/**
 * Gá»i Facebook Graph API (Meta) â€” User Token scope {@code user_posts}:
 * KOC KHÃ”NG cáº§n Facebook Page/Business, chá»‰ login Facebook Ä‘á»ƒ cáº¥p quyá»n Ä‘á»c bÃ i.
 *
 * <ul>
 *   <li>OAuth: dialog + access_token (chá»‰ codeâ†’token, khÃ´ng PKCE).</li>
 *   <li>Token háº¿t háº¡n: fb_exchange_token (long-lived ~60 ngÃ y).</li>
 *   <li>Metrics: Graph API khÃ´ng tráº£ follower cá»§a user cÃ¡ nhÃ¢n â†’ followerCount
 *       null, engagement Ä‘á»ƒ KOC thay báº±ng OAuth Facebook Page (tÆ°Æ¡ng lai).</li>
 *   <li>Verify bÃ i: {@code /me/posts} (user_posts) tÃ¬m id bÃ i + message.</li>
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
        // fb_exchange_token: Ä‘á»•i token cÅ© (60 ngÃ y) láº¥y long-lived token má»›i.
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
            throw new IllegalStateException("KhÃ´ng láº¥y Ä‘Æ°á»£c access_token tá»« Facebook: " + response);
        }
        Long expires = MetaGraphSupport.toLong(response.get("expires_in"));
        return new PlatformToken(accessToken, null, expires);
    }

    @Override
    @SuppressWarnings("unchecked")
    public PlatformUserInfo fetchUserInfo(String accessToken) {
        // user_posts: chá»‰ public_profile (id, name) â€” khÃ´ng cÃ³ follower_count user cÃ¡ nhÃ¢n.
        Map<String, Object> user = restClient.get()
                .uri(properties.baseUrl() + "/me?fields=id,name")
                .header("Authorization", "Bearer " + accessToken)
                .retrieve()
                .body(Map.class);

        if (user == null || user.get("name") == null) {
            throw new IllegalStateException("Facebook khÃ´ng tráº£ Ä‘Æ°á»£c user info: " + user);
        }
        return new PlatformUserInfo(String.valueOf(user.get("name")), null, null);
    }

    /**
     * BIZ-5 (multi-platform) â€” tÃ¬m bÃ i theo id qua {@code /me/posts} (phÃ¢n trang
     * tá»‘i Ä‘a MAX_PAGES). Facebook post khÃ´ng title; description = message,
     * hashtags bÃ³c tá»« message.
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
                throw new IllegalStateException("Facebook /me/posts tráº£ vá» rá»—ng");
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
