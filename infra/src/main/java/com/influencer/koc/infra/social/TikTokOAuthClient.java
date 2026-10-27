package com.influencer.koc.infra.social;

import com.influencer.koc.core.application.port.out.PlatformApiPort;
import com.influencer.koc.core.domain.model.PlatformType;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;

/**
 * Gọi TikTok OAuth API — RestClient. Client key/secret lấy từ application.yml.
 */
@Component
public class TikTokOAuthClient implements PlatformApiPort {

    private final SocialOAuthProperties properties;
    private final RestClient restClient;

    public TikTokOAuthClient(SocialOAuthProperties properties) {
        this.properties = properties;
        this.restClient = RestClient.create();
    }

    @Override
    public PlatformType platform() {
        return PlatformType.TIKTOK;
    }

    @Override
    public String buildAuthUrl(String state, String codeChallenge) {
        return properties.authUrl()
                + "?client_key=" + properties.clientKey()
                + "&scope=user.info.basic,user.info.stats,video.list"
                + "&response_type=code"
                + "&redirect_uri=" + encode(properties.redirectUri())
                + "&state=" + state
                + "&code_challenge=" + codeChallenge
                + "&code_challenge_method=S256";
    }

    @Override
    public PlatformToken exchangeCode(String code, String codeVerifier) {
        MultiValueMap<String, String> body = new LinkedMultiValueMap<>();
        body.add("client_key", properties.clientKey());
        body.add("client_secret", properties.clientSecret());
        body.add("code", code);
        body.add("grant_type", "authorization_code");
        body.add("redirect_uri", properties.redirectUri());
        body.add("code_verifier", codeVerifier);
        return requestToken(body);
    }

    @Override
    public PlatformToken refreshAccessToken(String refreshToken) {
        MultiValueMap<String, String> body = new LinkedMultiValueMap<>();
        body.add("client_key", properties.clientKey());
        body.add("client_secret", properties.clientSecret());
        body.add("grant_type", "refresh_token");
        body.add("refresh_token", refreshToken);
        return requestToken(body);
    }

    private PlatformToken requestToken(MultiValueMap<String, String> body) {
        Map<String, Object> response = restClient.post()
                .uri(properties.tokenUrl())
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(body)
                .retrieve()
                .body(Map.class);

        if (response == null || !(response.get("access_token") instanceof String accessToken)
                || accessToken.isBlank()) {
            throw new IllegalStateException("Không lấy được access_token từ TikTok: " + response);
        }
        String refresh = response.get("refresh_token") instanceof String r && !r.isBlank() ? r : null;
        Long expires = toLong(response.get("expires_in"));
        return new PlatformToken(accessToken, refresh, expires);
    }

    @Override
    public PlatformUserInfo fetchUserInfo(String accessToken) {
        Map<String, Object> response = restClient.get()
                .uri(properties.userInfoUrl() + "?fields=display_name,follower_count,likes_count")
                .header("Authorization", "Bearer " + accessToken)
                .retrieve()
                .body(Map.class);

        if (response == null || !response.containsKey("data")) {
            throw new IllegalStateException("Không lấy được user info từ TikTok: " + response);
        }

        // Response format: {"data": {"user": {...}}} — field nằm dưới data.user.
        @SuppressWarnings("unchecked")
        Map<String, Object> data = (Map<String, Object>) response.get("data");
        @SuppressWarnings("unchecked")
        Map<String, Object> user = data == null ? null : (Map<String, Object>) data.get("user");
        if (user == null) {
            throw new IllegalStateException("TikTok response thiếu data.user: " + response);
        }

        String displayName = (String) user.get("display_name");
        Integer followerCount = toInt(user.get("follower_count"));
        Long likesCount = toLong(user.get("likes_count"));

        return new PlatformUserInfo(displayName, followerCount, likesCount);
    }

    /** BIZ-5 — quét danh sách video (v2/video/list, fields=id,title,video_description,hashtag_name_list, phân trang). */
    @Override
    public PlatformVideoInfo fetchVideoInfo(String accessToken, String videoId) {
        String cursor = "0";
        for (int page = 0; page < MAX_VIDEO_PAGES; page++) {
            Map<String, Object> response = restClient.get()
                    .uri("https://open.tiktokapis.com/v2/video/list/?fields=id,title,video_description,hashtag_name_list"
                            + "&max_count=" + VIDEO_PAGE_SIZE + "&cursor=" + cursor)
                    .header("Authorization", "Bearer " + accessToken)
                    .retrieve()
                    .body(Map.class);

            if (response == null) {
                throw new IllegalStateException("TikTok video/list trả về rỗng");
            }
            Map<String, Object> error = response.get("error") instanceof Map<?, ?> e
                    ? castMap(e) : null;
            if (error != null && !isZeroCode(error.get("code"))) {
                throw new IllegalStateException("TikTok video/list lỗi: " + error);
            }
            @SuppressWarnings("unchecked")
            Map<String, Object> data = response.get("data") instanceof Map<?, ?> d
                    ? castMap(d) : null;
            if (data == null) {
                return new PlatformVideoInfo(videoId, false, null, null, List.of());
            }
            if (data.get("videos") instanceof List<?> videos) {
                for (Object item : videos) {
                    Map<String, Object> video = item instanceof Map<?, ?> v ? castMap(v) : null;
                    if (video != null && videoId.equals(String.valueOf(video.get("id")))) {
                        String title = video.get("title") == null ? null : video.get("title").toString();
                        String desc = video.get("video_description") == null ? null : video.get("video_description").toString();
                        @SuppressWarnings("unchecked")
                        List<String> hashtags = video.get("hashtag_name_list") instanceof List<?> h
                                ? h.stream().map(Object::toString).toList()
                                : List.of();
                        return new PlatformVideoInfo(videoId, true, title, desc, hashtags);
                    }
                }
            }
            boolean hasMore = Boolean.TRUE.equals(data.get("has_more"));
            if (!hasMore) {
                return new PlatformVideoInfo(videoId, false, null, null, List.of());
            }
            cursor = String.valueOf(data.getOrDefault("cursor", "0"));
        }
        return new PlatformVideoInfo(videoId, false, null, null, List.of());
    }

    private static final int MAX_VIDEO_PAGES = 20;

    private static final int VIDEO_PAGE_SIZE = 50;

    @SuppressWarnings("unchecked")
    private static Map<String, Object> castMap(Map<?, ?> map) {
        return (Map<String, Object>) map;
    }

    private static boolean isZeroCode(Object code) {
        if (code == null) {
            return true;
        }
        try {
            return Long.parseLong(code.toString()) == 0L;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private static String encode(String value) {
        try {
            return java.net.URLEncoder.encode(value, java.nio.charset.StandardCharsets.UTF_8);
        } catch (Exception e) {
            return value;
        }
    }

    private static Integer toInt(Object value) {
        if (value == null) return null;
        if (value instanceof Integer i) return i;
        if (value instanceof Number n) return n.intValue();
        return Integer.parseInt(value.toString());
    }

    private static Long toLong(Object value) {
        if (value == null) return null;
        if (value instanceof Long l) return l;
        if (value instanceof Number n) return n.longValue();
        return Long.parseLong(value.toString());
    }
}
