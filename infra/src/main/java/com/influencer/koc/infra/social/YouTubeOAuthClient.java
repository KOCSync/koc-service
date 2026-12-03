package com.influencer.koc.infra.social;

import com.fasterxml.jackson.databind.JsonNode;
import com.influencer.koc.core.application.port.out.PlatformApiPort;
import com.influencer.koc.core.domain.exception.SocialReauthorizationException;
import com.influencer.koc.core.domain.exception.SocialScopeException;
import com.influencer.koc.core.domain.exception.YouTubeAuthorizationException;
import com.influencer.koc.core.domain.model.PlatformType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.List;

@Component
public class YouTubeOAuthClient implements PlatformApiPort {
    private static final Logger log = LoggerFactory.getLogger(YouTubeOAuthClient.class);
    private static final String TOKEN_URL = "https://oauth2.googleapis.com/token";
    private static final String CHANNEL_URL = "https://www.googleapis.com/youtube/v3/channels?part=snippet,statistics&mine=true";
    private final YouTubeOAuthProperties properties;
    private final RestClient client;
    private final YouTubeQuotaBudget budget;

    @Autowired
    public YouTubeOAuthClient(YouTubeOAuthProperties properties, YouTubeQuotaBudget budget) {
        this(properties, createClient(), budget);
    }

    YouTubeOAuthClient(YouTubeOAuthProperties properties, RestClient client) {
        this(properties, client, null);
    }

    YouTubeOAuthClient(YouTubeOAuthProperties properties, RestClient client, YouTubeQuotaBudget budget) {
        this.properties = properties;
        this.client = client;
        this.budget = budget;
    }

    private static RestClient createClient() {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5000);
        factory.setReadTimeout(10000);
        return RestClient.builder().requestFactory(factory).build();
    }

    @Override public PlatformType platform() { return PlatformType.YOUTUBE; }

    @Override
    public String buildAuthUrl(String state, String codeChallenge) {
        return authorizationUrl(state, codeChallenge, false);
    }

    @Override
    public String buildPostingAuthUrl(String state, String codeChallenge) {
        return authorizationUrl(state, codeChallenge, true);
    }

    private String authorizationUrl(String state, String codeChallenge, boolean posting) {
        requireConfigured();
        return UriComponentsBuilder.fromUriString("https://accounts.google.com/o/oauth2/v2/auth")
                .queryParam("client_id", properties.clientId())
                .queryParam("redirect_uri", properties.redirectUri())
                .queryParam("response_type", "code")
                .queryParam("scope", "https://www.googleapis.com/auth/youtube.readonly"
                        + (posting ? " https://www.googleapis.com/auth/youtube.upload https://www.googleapis.com/auth/yt-analytics.readonly" : ""))
                .queryParam("include_granted_scopes", "true")
                .queryParam("access_type", "offline")
                .queryParam("prompt", "consent")
                .queryParam("state", state)
                .queryParam("code_challenge", codeChallenge)
                .queryParam("code_challenge_method", "S256")
                .build().encode().toUriString();
    }

    @Override
    public PlatformToken exchangeCode(String code, String codeVerifier) {
        return token("authorization_code", "code", code, codeVerifier);
    }

    @Override
    public PlatformToken refreshAccessToken(String refreshToken) {
        return token("refresh_token", "refresh_token", refreshToken, null);
    }

    private PlatformToken token(String grant, String key, String value, String verifier) {
        requireConfigured();
        var form = new LinkedMultiValueMap<String, String>();
        form.add("client_id", properties.clientId());
        form.add("client_secret", properties.clientSecret());
        form.add("grant_type", grant);
        form.add(key, value);
        if (verifier != null) {
            form.add("redirect_uri", properties.redirectUri());
            form.add("code_verifier", verifier);
        }
        JsonNode response;
        try {
            response = client.post().uri(TOKEN_URL).contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form).retrieve().body(JsonNode.class);
        } catch (RestClientResponseException e) {
            JsonNode body = null;
            try { body = e.getResponseBodyAs(JsonNode.class); } catch (RuntimeException ignored) { }
            if ("refresh_token".equals(grant) && body != null && "invalid_grant".equals(body.path("error").asText())) {
                throw new SocialReauthorizationException("YouTube");
            }
            if (body != null && "invalid_grant".equals(body.path("error").asText())) {
                throw new YouTubeAuthorizationException("token", "YOUTUBE_AUTH_EXPIRED", "Phiên cấp quyền Google đã hết hạn hoặc đã được sử dụng. Vui lòng xác thực lại.");
            }
            throw failure("token", e.getStatusCode().value());
        } catch (RestClientException e) {
            throw failure("token", null);
        }
        String access = text(response, "access_token");
        Long expiry = count(response, "expires_in");
        if (access == null || expiry == null || expiry <= 0) throw failure("token response", null);
        return new PlatformToken(access, text(response, "refresh_token"), expiry, null, text(response, "scope"));
    }

    @Override
    public PlatformUserInfo fetchUserInfo(String accessToken) {
        JsonNode items = get(CHANNEL_URL, accessToken).path("items");
        // Never silently choose one channel from an ambiguous response.
        if (items.isArray() && items.isEmpty()) throw new YouTubeAuthorizationException("channel selection", "YOUTUBE_NO_CHANNEL",
                "Tài khoản Google này chưa có kênh YouTube. Hãy tạo hoặc chọn đúng kênh rồi xác thực lại.");
        if (!items.isArray() || items.size() != 1) throw failure("channel selection", null);
        JsonNode channel = items.get(0);
        String id = text(channel, "id");
        String title = text(channel.path("snippet"), "title");
        JsonNode stats = channel.path("statistics");
        Long subscribers = stats.path("hiddenSubscriberCount").asBoolean(false) ? null : count(stats, "subscriberCount");
        Long videos = count(stats, "videoCount");
        if (id == null || title == null || videos == null
                || (!stats.path("hiddenSubscriberCount").asBoolean(false) && subscribers == null)
                || (subscribers != null && subscribers > Integer.MAX_VALUE)) {
            throw failure("channel response", null);
        }
        String avatar = text(channel.path("snippet").path("thumbnails").path("default"), "url");
        // YouTube has no aggregate channel likes/following statistic; do not invent one.
        return new PlatformUserInfo(title, subscribers == null ? null : subscribers.intValue(), null,
                id, null, avatar, null, videos);
    }

    @Override
    public PlatformVideoInfo fetchVideoInfo(String accessToken, String videoId) {
        if (videoId == null || !videoId.matches("[A-Za-z0-9_-]{11}")) {
            throw new IllegalArgumentException("Invalid YouTube video ID");
        }
        String ownedChannel = fetchUserInfo(accessToken).openId();
        JsonNode items = get("https://www.googleapis.com/youtube/v3/videos?part=snippet,statistics&id=" + videoId, accessToken).path("items");
        if (!items.isArray()) throw failure("video response", null);
        if (items.isEmpty()) return new PlatformVideoInfo(videoId, false, null, null, List.of());
        JsonNode video = items.get(0);
        if (!ownedChannel.equals(text(video.path("snippet"), "channelId"))) {
            return new PlatformVideoInfo(videoId, false, null, null, List.of());
        }
        JsonNode stats = video.path("statistics");
        return new PlatformVideoInfo(videoId, true, text(video.path("snippet"), "title"),
                text(video.path("snippet"), "description"), List.of(),
                integer(stats, "viewCount"), integer(stats, "likeCount"), integer(stats, "commentCount"), null);
    }

    private JsonNode get(String url, String token) {
        if (budget != null) budget.take("DATA");
        try {
            JsonNode response = client.get().uri(url).headers(h -> h.setBearerAuth(token)).retrieve().body(JsonNode.class);
            if (response == null) throw failure("empty response", null);
            return response;
        } catch (RestClientResponseException e) {
            if (e.getStatusCode().value() == 401) throw new SocialReauthorizationException("YouTube");
            JsonNode body = null;
            try { body = e.getResponseBodyAs(JsonNode.class); } catch (RuntimeException ignored) { }
            String reason = body == null ? "" : body.path("error").path("errors").path(0).path("reason").asText();
            if (java.util.Set.of("quotaExceeded", "dailyLimitExceeded").contains(reason) && budget != null) {
                budget.block("DATA");
                throw new com.influencer.koc.core.application.port.out.YouTubePublishingPort.Failure("QUOTA_DATA", budget.resetAt());
            }
            if ("accessNotConfigured".equals(reason) || (body != null && "SERVICE_DISABLED".equals(body.path("error").path("details").path(0).path("reason").asText()))) {
                throw new YouTubeAuthorizationException("data", "YOUTUBE_API_DISABLED", "YouTube Data API chưa được bật cho ứng dụng. Vui lòng liên hệ quản trị viên.");
            }
            if (body != null && "ACCESS_TOKEN_SCOPE_INSUFFICIENT".equals(
                    body.path("error").path("details").path(0).path("reason").asText())) {
                throw new SocialScopeException("YouTube");
            }
            throw failure("data", e.getStatusCode().value());
        } catch (RestClientException e) {
            throw failure("data", null);
        }
    }

    private void requireConfigured() {
        if (properties.clientId() == null || properties.clientId().isBlank()
                || properties.clientSecret() == null || properties.clientSecret().isBlank()
                || properties.redirectUri() == null || properties.redirectUri().isBlank()) {
            throw new IllegalStateException("YouTube OAuth is not configured");
        }
    }

    private static IllegalStateException failure(String operation, Integer status) {
        log.warn("YouTube {} failed; HTTP status {}", operation, status);
        return new YouTubeAuthorizationException(operation, "YOUTUBE_REQUEST_FAILED", "Chưa lấy được thông tin kênh YouTube. Vui lòng thử lại hoặc liên hệ hỗ trợ.");
    }

    private static String text(JsonNode node, String field) {
        if (node == null || !node.path(field).isTextual() || node.path(field).asText().isBlank()) return null;
        return node.path(field).asText();
    }

    private static Long count(JsonNode node, String field) {
        if (node == null || node.path(field).isMissingNode() || node.path(field).isNull()) return null;
        try {
            long value = Long.parseLong(node.path(field).asText());
            if (value < 0) throw new NumberFormatException();
            return value;
        } catch (NumberFormatException e) {
            throw failure("invalid statistic", null);
        }
    }

    private static Integer integer(JsonNode node, String field) {
        Long value = count(node, field);
        if (value != null && value > Integer.MAX_VALUE) throw failure("statistic exceeds supported range", null);
        return value == null ? null : value.intValue();
    }
}
