package com.influencer.koc.infra.social;

import com.influencer.koc.core.application.port.out.PlatformApiPort;
import com.influencer.koc.core.domain.model.PlatformType;
import com.influencer.koc.core.domain.exception.SocialScopeException;
import com.influencer.koc.core.domain.exception.SocialReauthorizationException;
import org.springframework.http.MediaType;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

@Component
public class TikTokOAuthClient implements PlatformApiPort {
    private static final Logger log = LoggerFactory.getLogger(TikTokOAuthClient.class);
    private final SocialOAuthProperties properties;
    private final RestClient restClient;

    @Autowired
    public TikTokOAuthClient(SocialOAuthProperties properties) {
        this.properties = properties;
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5000);
        factory.setReadTimeout(10000);
        this.restClient = RestClient.builder().requestFactory(factory).build();
    }

    TikTokOAuthClient(SocialOAuthProperties properties, RestClient restClient) {
        this.properties = properties;
        this.restClient = restClient;
    }

    @Override public PlatformType platform() { return PlatformType.TIKTOK; }

    @Override
    public String buildAuthUrl(String state, String codeChallenge) {
        return buildAuthUrl(state, codeChallenge, false);
    }

    @Override
    public String buildPostingAuthUrl(String state, String codeChallenge) {
        return buildAuthUrl(state, codeChallenge, true);
    }

    private String buildAuthUrl(String state, String codeChallenge, boolean posting) {
        return properties.authUrl() + "?client_key=" + properties.clientKey()
                + "&scope=user.info.basic,user.info.stats,video.list" + (posting ? ",video.publish" : "") + "&response_type=code"
                + "&redirect_uri=" + encode(properties.redirectUri()) + "&state=" + state
                + "&code_challenge=" + codeChallenge + "&code_challenge_method=S256";
    }

    @Override
    public PlatformToken exchangeCode(String code, String codeVerifier) {
        MultiValueMap<String, String> body = new LinkedMultiValueMap<>();
        body.add("client_key", properties.clientKey()); body.add("client_secret", properties.clientSecret());
        body.add("code", code); body.add("grant_type", "authorization_code");
        body.add("redirect_uri", properties.redirectUri()); body.add("code_verifier", codeVerifier);
        PlatformToken token = requestToken(body);
        if (token.refreshToken() == null || token.expiresInSeconds() == null || token.expiresInSeconds() <= 0
                || token.openId() == null || token.openId().isBlank()) {
            log.warn("TikTok OAuth token response is missing required fields");
            throw new IllegalStateException("TikTok token response is incomplete");
        }
        return token;
    }

    @Override
    public PlatformToken refreshAccessToken(String refreshToken) {
        MultiValueMap<String, String> body = new LinkedMultiValueMap<>();
        body.add("client_key", properties.clientKey()); body.add("client_secret", properties.clientSecret());
        body.add("grant_type", "refresh_token"); body.add("refresh_token", refreshToken);
        try {
            return requestToken(body);
        } catch (InvalidRefreshTokenException e) {
            log.warn("TikTok refresh token is invalid or expired; reauthorization required");
            throw new SocialReauthorizationException();
        }
    }

    private PlatformToken requestToken(MultiValueMap<String, String> body) {
        Map<String, Object> response;
        try {
            response = restClient.post().uri(properties.tokenUrl())
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED).body(body).retrieve().body(Map.class);
        } catch (RestClientResponseException e) {
            Map<?, ?> error = null;
            try { error = e.getResponseBodyAs(Map.class); } catch (RuntimeException ignored) { }
            if ("refresh_token".equals(body.getFirst("grant_type")) && error != null && "invalid_grant".equals(error.get("error"))) {
                throw new InvalidRefreshTokenException();
            }
            log.warn("TikTok OAuth token request failed with HTTP status {}", e.getStatusCode().value());
            throw new IllegalStateException("TikTok token request failed");
        } catch (RestClientException e) {
            log.warn("TikTok OAuth token request failed");
            throw new IllegalStateException("TikTok token request failed");
        }
        if (response != null && "refresh_token".equals(body.getFirst("grant_type")) && "invalid_grant".equals(response.get("error"))) {
            throw new InvalidRefreshTokenException();
        }
        if (response == null || !(response.get("access_token") instanceof String token) || token.isBlank()) {
            log.warn("TikTok OAuth token response was unsuccessful");
            throw new IllegalStateException("TikTok did not return an access token");
        }
        String refresh = response.get("refresh_token") instanceof String value && !value.isBlank() ? value : null;
        return new PlatformToken(token, refresh, toLong(response.get("expires_in")), text(response, "open_id"));
    }

    @Override
    public PlatformUserInfo fetchUserInfo(String accessToken) {
        Map<String, Object> response;
        try {
            response = restClient.get()
                    .uri(properties.userInfoUrl() + "?fields=open_id,union_id,avatar_url,display_name,follower_count,following_count,likes_count,video_count")
                    .header("Authorization", "Bearer " + accessToken).retrieve().body(Map.class);
        } catch (RestClientResponseException e) {
            Map<?, ?> errorBody = null;
            try { errorBody = e.getResponseBodyAs(Map.class); } catch (RuntimeException ignored) { }
            if (errorBody != null && errorBody.get("error") instanceof Map<?, ?> error && isScopeError(error.get("code"))) {
                log.warn("TikTok user info requires additional user authorization");
                throw new SocialScopeException();
            }
            log.warn("TikTok user info request failed with HTTP status {}", e.getStatusCode().value());
            throw new IllegalStateException("TikTok user info request failed");
        } catch (RestClientException e) {
            log.warn("TikTok user info request failed");
            throw new IllegalStateException("TikTok user info request failed");
        }
        Map<String, Object> error = response != null && response.get("error") instanceof Map<?, ?> value ? cast(value) : null;
        if (error != null && error.get("code") != null && !"ok".equals(error.get("code"))) {
            if (isScopeError(error.get("code"))) {
                log.warn("TikTok user info requires additional user authorization");
                throw new SocialScopeException();
            }
            log.warn("TikTok user info response was unsuccessful");
            throw new IllegalStateException("TikTok user info request failed");
        }
        Map<String, Object> data = response != null && response.get("data") instanceof Map<?, ?> value ? cast(value) : null;
        Map<String, Object> user = data != null && data.get("user") instanceof Map<?, ?> value ? cast(value) : null;
        if (user == null) throw new IllegalStateException("TikTok response is missing data.user");
        Long followers = toLong(user.get("follower_count"));
        Long following = toLong(user.get("following_count"));
        Long likes = toLong(user.get("likes_count"));
        Long videos = toLong(user.get("video_count"));
        if (followers == null || followers < 0 || followers > Integer.MAX_VALUE || following == null || following < 0
                || likes == null || likes < 0 || videos == null || videos < 0) {
            throw new IllegalStateException("TikTok response is missing valid statistics");
        }
        return new PlatformUserInfo(text(user, "display_name"), followers.intValue(), likes,
                text(user, "open_id"), text(user, "union_id"), text(user, "avatar_url"), following, videos);
    }

    /** Query Videos proves the ID belongs to the user represented by the access token. */
    @Override
    public VideoPage listVideos(String accessToken, Long cursor, int maxCount) {
        Map<String, Object> body = new java.util.LinkedHashMap<>();
        body.put("max_count", maxCount);
        if (cursor != null) body.put("cursor", cursor);
        Map<String, Object> response;
        try {
            response = restClient.post()
                    .uri("https://open.tiktokapis.com/v2/video/list/?fields=id,title,create_time,duration,embed_link,like_count,comment_count,share_count,view_count")
                    .header("Authorization", "Bearer " + accessToken).contentType(MediaType.APPLICATION_JSON)
                    .body(body).retrieve().body(Map.class);
        } catch (RestClientResponseException e) {
            Map<?, ?> payload = null;
            try { payload = e.getResponseBodyAs(Map.class); } catch (RuntimeException ignored) { }
            if (payload != null && payload.get("error") instanceof Map<?, ?> error && isScopeError(error.get("code"))) {
                log.warn("TikTok video list requires additional user authorization");
                throw new SocialScopeException();
            }
            log.warn("TikTok video list failed with HTTP status {}", e.getStatusCode().value());
            throw new IllegalStateException("TikTok video list request failed");
        } catch (RestClientException e) {
            log.warn("TikTok video list request failed");
            throw new IllegalStateException("TikTok video list request failed");
        }
        Map<String, Object> error = response != null && response.get("error") instanceof Map<?, ?> value ? cast(value) : null;
        if (error != null && error.get("code") != null && !"ok".equals(error.get("code"))) {
            if (isScopeError(error.get("code"))) throw new SocialScopeException();
            throw new IllegalStateException("TikTok video list request failed");
        }
        Map<String, Object> data = response != null && response.get("data") instanceof Map<?, ?> value ? cast(value) : null;
        if (data == null || !(data.get("videos") instanceof List<?> videos) || !(data.get("has_more") instanceof Boolean hasMore)) {
            throw new IllegalStateException("TikTok video list response is incomplete");
        }
        Long nextCursor = toLong(data.get("cursor"));
        if (hasMore && nextCursor == null) throw new IllegalStateException("TikTok video list cursor is missing");
        List<VideoItem> items = videos.stream().map(item -> {
            if (!(item instanceof Map<?, ?> raw)) throw new IllegalStateException("Invalid TikTok video");
            Map<String, Object> video = cast(raw);
            return new VideoItem(text(video, "id"), text(video, "title"), toLong(video.get("create_time")),
                    toLong(video.get("duration")), text(video, "embed_link"), toLong(video.get("like_count")),
                    toLong(video.get("comment_count")), toLong(video.get("share_count")), toLong(video.get("view_count")));
        }).toList();
        return new VideoPage(items, nextCursor, hasMore);
    }

    /** Query Videos proves the ID belongs to the user represented by the access token. */
    @Override
    public PlatformVideoInfo fetchVideoInfo(String accessToken, String videoId) {
        Map<String, Object> response;
        try {
            response = restClient.post()
                    .uri("https://open.tiktokapis.com/v2/video/query/?fields=id,title,video_description,view_count,like_count,comment_count,share_count")
                    .header("Authorization", "Bearer " + accessToken).contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("filters", Map.of("video_ids", List.of(videoId))))
                    .retrieve().body(Map.class);
        } catch (RestClientResponseException e) {
            Map<?, ?> payload = null;
            try { payload = e.getResponseBodyAs(Map.class); } catch (RuntimeException ignored) { }
            if (payload != null && payload.get("error") instanceof Map<?, ?> error && isScopeError(error.get("code"))) {
                log.warn("TikTok video query requires additional user authorization");
                throw new SocialScopeException();
            }
            log.warn("TikTok video query failed with HTTP status {}", e.getStatusCode().value());
            throw new IllegalStateException("TikTok video query request failed");
        } catch (RestClientException e) {
            log.warn("TikTok video query request failed");
            throw new IllegalStateException("TikTok video query request failed");
        }
        if (response == null) throw new IllegalStateException("TikTok video/query returned no body");
        Map<String, Object> error = response.get("error") instanceof Map<?, ?> value ? cast(value) : null;
        if (error != null && error.get("code") != null && !"ok".equals(error.get("code"))) {
            if (isScopeError(error.get("code"))) throw new SocialScopeException();
            log.warn("TikTok video query returned an error");
            throw new IllegalStateException("TikTok video query request failed");
        }
        Map<String, Object> data = response.get("data") instanceof Map<?, ?> value ? cast(value) : null;
        if (data != null && data.get("videos") instanceof List<?> videos) {
            for (Object item : videos) {
                Map<String, Object> video = item instanceof Map<?, ?> value ? cast(value) : null;
                if (video != null && videoId.equals(String.valueOf(video.get("id")))) {
                    String description = text(video, "video_description");
                    List<String> hashtags = MetaGraphSupport.extractHashtags(description);
                    return new PlatformVideoInfo(videoId, true, text(video, "title"),
                            description, hashtags, checkedMetric(video.get("view_count")),
                            checkedMetric(video.get("like_count")), checkedMetric(video.get("comment_count")),
                            checkedMetric(video.get("share_count")));
                }
            }
        } else throw new IllegalStateException("TikTok video query response is incomplete");
        return new PlatformVideoInfo(videoId, false, null, null, List.of(), null, null, null, null);
    }

    private static String text(Map<String, Object> map, String key) { return map.get(key) == null ? null : map.get(key).toString(); }
    private static final class InvalidRefreshTokenException extends RuntimeException { }
    private static boolean isScopeError(Object code) {
        return "scope_not_authorized".equals(code) || "scope_permission_missed".equals(code);
    }
    @SuppressWarnings("unchecked") private static Map<String, Object> cast(Map<?, ?> map) { return (Map<String, Object>) map; }
    private static Integer checkedMetric(Object value) {
        if (value == null) return null;
        Long number = toLong(value);
        if (number == null || number < 0 || number > Integer.MAX_VALUE) {
            throw new IllegalStateException("TikTok video metric is outside the supported range");
        }
        return number.intValue();
    }
    private static String encode(String value) { return URLEncoder.encode(value, StandardCharsets.UTF_8); }
    private static Integer toInt(Object value) { if (value == null) return null; try { return value instanceof Number n ? n.intValue() : Integer.parseInt(value.toString()); } catch (NumberFormatException e) { return null; } }
    private static Long toLong(Object value) { if (value == null) return null; try { return value instanceof Number n ? n.longValue() : Long.parseLong(value.toString()); } catch (NumberFormatException e) { return null; } }
}
