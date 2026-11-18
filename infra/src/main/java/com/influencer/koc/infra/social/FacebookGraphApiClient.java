package com.influencer.koc.infra.social;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.influencer.koc.core.application.port.out.PlatformApiPort;
import com.influencer.koc.core.domain.model.PlatformType;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.net.URI;
import java.util.List;
import java.util.Map;

@Component
public class FacebookGraphApiClient implements PlatformApiPort {

    private static final int MAX_PAGES = 20;
    private static final int PAGE_SIZE = 100;
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final FacebookOAuthProperties properties;
    private final RestClient restClient;

    @Autowired
    public FacebookGraphApiClient(FacebookOAuthProperties properties) {
        this(properties, RestClient.create());
    }

    FacebookGraphApiClient(FacebookOAuthProperties properties, RestClient restClient) {
        this.properties = properties;
        this.restClient = restClient;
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
        try {
            String raw = restClient.get()
                    .uri(URI.create(url))
                    .retrieve()
                    .body(String.class);
            Map<String, Object> response = MAPPER.readValue(raw, new TypeReference<Map<String, Object>>() {});
            if (response == null || !(response.get("access_token") instanceof String accessToken)
                    || accessToken.isBlank()) {
                throw new IllegalStateException("Khong lay duoc access_token tu Facebook: " + response);
            }
            Long expires = MetaGraphSupport.toLong(response.get("expires_in"));
            return new PlatformToken(accessToken, null, expires);
        } catch (Exception e) {
            throw new IllegalStateException("Loi parse response tu Facebook: " + e.getMessage(), e);
        }
    }

    private Map<String, Object> getJson(String url, String accessToken) {
        try {
            String raw = restClient.get()
                    .uri(URI.create(url))
                    .header("Authorization", "Bearer " + accessToken)
                    .retrieve()
                    .body(String.class);
            return MAPPER.readValue(raw, new TypeReference<Map<String, Object>>() {});
        } catch (Exception e) {
            throw new IllegalStateException("Loi goi Facebook API: " + e.getMessage(), e);
        }
    }

    @Override
    public PlatformUserInfo fetchUserInfo(String accessToken) {
        Map<String, Object> user = getJson(
                properties.baseUrl() + "/me?fields=id,name", accessToken);

        if (user == null || user.get("name") == null) {
            throw new IllegalStateException("Facebook khong tra duoc user info: " + user);
        }
        String name = String.valueOf(user.get("name"));

        Map<String, Object> accounts = getJson(
                properties.baseUrl() + "/me/accounts?fields=id,name,access_token", accessToken);

        List<Map<String, Object>> pages = MetaGraphSupport.listOf(accounts.get("data"));
        if (pages.isEmpty()) {
            throw new IllegalStateException(
                    "Tai khoan Facebook khong co Page — can co Facebook Page de lay so lieu. "
                  + "Tao Page tai facebook.com/pages/create");
        }
        Map<String, Object> firstPage = pages.get(0);
        String pageToken = String.valueOf(firstPage.get("access_token"));
        String pageId = String.valueOf(firstPage.get("id"));

        Map<String, Object> pageInfo = getJson(
                properties.baseUrl() + "/" + pageId + "?fields=followers_count,name", pageToken);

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
            Map<String, Object> response = getJson(url, accessToken);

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