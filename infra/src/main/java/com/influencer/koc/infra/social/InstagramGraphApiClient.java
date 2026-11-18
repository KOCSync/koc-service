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
public class InstagramGraphApiClient implements PlatformApiPort {

    private static final int MAX_PAGES = 20;
    private static final int PAGE_SIZE = 100;
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final InstagramOAuthProperties properties;
    private final RestClient restClient;

    @Autowired
    public InstagramGraphApiClient(InstagramOAuthProperties properties) {
        this(properties, RestClient.create());
    }

    InstagramGraphApiClient(InstagramOAuthProperties properties, RestClient restClient) {
        this.properties = properties;
        this.restClient = restClient;
    }

    private record IgAccount(String id, String username) {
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
            throw new IllegalStateException("Loi goi Instagram/Facebook API: " + e.getMessage(), e);
        }
    }

    private IgAccount resolveIgAccount(String accessToken) {
        String fields = MetaGraphSupport.encode(
                "name,fan_count,instagram_business_account{username,followers_count}");
        Map<String, Object> response = getJson(
                properties.baseUrl() + "/me/accounts?fields=" + fields, accessToken);

        if (response == null) {
            throw new IllegalStateException("Instagram/Facebook khong tra duoc /me/accounts");
        }
        for (Map<String, Object> page : MetaGraphSupport.listOf(response.get("data"))) {
            Map<String, Object> igAccount = MetaGraphSupport.mapOf(page.get("instagram_business_account"));
            if (page.get("id") != null && igAccount != null && igAccount.get("username") != null) {
                return new IgAccount(page.get("id").toString(), igAccount.get("username").toString());
            }
        }
        throw new IllegalStateException(
                "Khong tim thay Instagram Business Account nao duoc link vao Facebook Page cua ban");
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
        try {
            String raw = restClient.get()
                    .uri(URI.create(url))
                    .retrieve()
                    .body(String.class);
            Map<String, Object> response = MAPPER.readValue(raw, new TypeReference<Map<String, Object>>() {});
            if (response == null || !(response.get("access_token") instanceof String accessToken)
                    || accessToken.isBlank()) {
                throw new IllegalStateException("Khong lay duoc access_token tu Instagram/Facebook: " + response);
            }
            Long expires = MetaGraphSupport.toLong(response.get("expires_in"));
            return new PlatformToken(accessToken, null, expires);
        } catch (Exception e) {
            throw new IllegalStateException("Loi parse response tu Instagram/Facebook: " + e.getMessage(), e);
        }
    }

    @Override
    public PlatformUserInfo fetchUserInfo(String accessToken) {
        String fields = MetaGraphSupport.encode(
                "name,fan_count,instagram_business_account{username,followers_count}");
        Map<String, Object> response = getJson(
                properties.baseUrl() + "/me/accounts?fields=" + fields, accessToken);

        if (response == null) {
            throw new IllegalStateException("Instagram/Facebook khong tra duoc /me/accounts");
        }
        for (Map<String, Object> page : MetaGraphSupport.listOf(response.get("data"))) {
            Map<String, Object> igAccount = MetaGraphSupport.mapOf(page.get("instagram_business_account"));
            if (igAccount == null || igAccount.get("username") == null) {
                continue;
            }
            Integer followers = igAccount.get("followers_count") instanceof Number n
                    ? n.intValue() : null;
            return new PlatformUserInfo(igAccount.get("username").toString(), followers, null);
        }
        throw new IllegalStateException(
                "Khong tim thay Instagram Business Account nao duoc link vao Facebook Page cua ban");
    }

    @Override
    public PlatformVideoInfo fetchVideoInfo(String accessToken, String videoId) {
        String igId = resolveIgAccount(accessToken).id();
        String url = properties.baseUrl() + "/" + igId
                + "/media?fields=id,caption,permalink&limit=" + PAGE_SIZE;
        for (int page = 0; page < MAX_PAGES; page++) {
            Map<String, Object> response = getJson(url, accessToken);

            if (response == null) {
                throw new IllegalStateException("Instagram /media tra ve rong");
            }
            for (Map<String, Object> media : MetaGraphSupport.listOf(response.get("data"))) {
                if (videoId.equals(media.get("id"))) {
                    String caption = media.get("caption") == null ? null : media.get("caption").toString();
                    return new PlatformVideoInfo(videoId, true, null, caption,
                            MetaGraphSupport.extractHashtags(caption), null, null, null, null);
                }
            }
            String after = response.get("paging") instanceof Map<?, ?> paging
                    && paging.get("cursors") instanceof Map<?, ?> cursors
                    && cursors.get("after") != null ? cursors.get("after").toString() : null;
            if (after == null) {
                return new PlatformVideoInfo(videoId, false, null, null, List.of(), null, null, null, null);
            }
            url = properties.baseUrl() + "/" + igId
                    + "/media?fields=id,caption,permalink&limit=" + PAGE_SIZE + "&after=" + after;
        }
        return new PlatformVideoInfo(videoId, false, null, null, List.of(), null, null, null, null);
    }
}