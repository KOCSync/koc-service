package com.influencer.koc.infra.social;

import com.influencer.koc.core.application.port.out.TikTokPostingPort;
import com.influencer.koc.core.domain.exception.SocialScopeException;
import com.influencer.koc.core.application.service.TikTokPostingPolicy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.util.List;
import java.util.Map;
import java.net.URI;
import java.util.LinkedHashMap;

@Component
public class TikTokPostingClient implements TikTokPostingPort {
    private static final Logger log = LoggerFactory.getLogger(TikTokPostingClient.class);
    private static final String BASE = "https://open.tiktokapis.com/v2/post/publish/";
    private final RestClient client;
    private final String verifiedMediaPrefix;

    @Autowired
    public TikTokPostingClient(@Value("${app.tiktok-posting.verified-media-prefix:}") String verifiedMediaPrefix) {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5000);
        factory.setReadTimeout(10000);
        this.client = RestClient.builder().requestFactory(factory).build();
        this.verifiedMediaPrefix = verifiedMediaPrefix;
    }

    TikTokPostingClient(RestClient client, String verifiedMediaPrefix) {
        this.client = client;
        this.verifiedMediaPrefix = verifiedMediaPrefix;
    }

    @Override
    public CreatorInfo getCreatorInfo(String accessToken) {
        Map<?, ?> data = post("creator_info/query/", accessToken, Map.of());
        Object options = data.get("privacy_level_options");
        Object duration = data.get("max_video_post_duration_sec");
        if (!(options instanceof List<?> list) || list.isEmpty()
                || !(duration instanceof Number max) || max.intValue() <= 0
                || !(data.get("comment_disabled") instanceof Boolean)
                || !(data.get("duet_disabled") instanceof Boolean)
                || !(data.get("stitch_disabled") instanceof Boolean)
                || !(data.get("creator_nickname") instanceof String nickname) || nickname.isBlank()) {
            throw new IllegalStateException("TikTok creator info response is incomplete");
        }
        if (list.stream().anyMatch(item -> !(item instanceof String))) {
            throw new IllegalStateException("TikTok creator privacy options are invalid");
        }
        return new CreatorInfo(string(data, "creator_username"), nickname, string(data, "creator_avatar_url"),
                list.stream().map(String.class::cast).toList(), (Boolean) data.get("comment_disabled"),
                (Boolean) data.get("duet_disabled"), (Boolean) data.get("stitch_disabled"), max.intValue());
    }

    @Override
    public PostingStatus getStatus(String accessToken, String publishId) {
        if (publishId == null || publishId.isBlank()) throw new IllegalArgumentException("publishId is required");
        Map<?, ?> data = post("status/fetch/", accessToken, Map.of("publish_id", publishId));
        String status = string(data, "status");
        if (status == null || status.isBlank()) throw new IllegalStateException("TikTok posting status is missing");
        List<String> ids = data.get("publicaly_available_post_id") instanceof List<?> values
                ? values.stream().map(String::valueOf).toList() : List.of();
        return new PostingStatus(status, string(data, "fail_reason"), ids);
    }

    @Override
    public String initDirectPost(String accessToken, DirectPostRequest request) {
        if (request == null) throw new IllegalArgumentException("TikTok post request is required");
        validateMediaUrl(request.mediaUrl());
        CreatorInfo creator;
        try {
            creator = getCreatorInfo(accessToken);
        } catch (SocialScopeException e) {
            throw new NotSubmitted("Tài khoản TikTok cần cấp lại quyền đăng video.publish.");
        } catch (RuntimeException e) {
            throw new NotSubmitted("Chưa kiểm tra được quyền đăng của tài khoản TikTok. Hãy thử lại.");
        }
        TikTokPostingPolicy.validate(creator, request.settings(), request.photo(), request.durationSeconds());
        PostSettings settings = request.settings();
        Map<String, Object> postInfo = new LinkedHashMap<>();
        postInfo.put("privacy_level", settings.privacy());
        postInfo.put("disable_comment", !settings.allowComments());
        postInfo.put("brand_content_toggle", settings.brandedContent());
        postInfo.put("brand_organic_toggle", settings.ownBrand());
        if (request.photo()) {
            if (settings.caption() != null && !settings.caption().isBlank()) postInfo.put("description", settings.caption());
        } else {
            if (settings.caption() != null && !settings.caption().isBlank()) postInfo.put("title", settings.caption());
            postInfo.put("disable_duet", !settings.allowDuet());
            postInfo.put("disable_stitch", !settings.allowStitch());
            postInfo.put("is_aigc", settings.aiGenerated());
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("post_info", postInfo);
        if (request.photo()) {
            body.put("source_info", Map.of("source", "PULL_FROM_URL", "photo_images", List.of(request.mediaUrl()), "photo_cover_index", 0));
            body.put("post_mode", "DIRECT_POST");
            body.put("media_type", "PHOTO");
            body.put("is_aigc", settings.aiGenerated());
        } else {
            body.put("source_info", Map.of("source", "PULL_FROM_URL", "video_url", request.mediaUrl()));
        }
        Map<?, ?> data = post(request.photo() ? "content/init/" : "video/init/", accessToken, body);
        String publishId = string(data, "publish_id");
        if (publishId == null || publishId.isBlank() || publishId.length() > 64) {
            throw new IllegalStateException("TikTok did not return a valid publishing identifier");
        }
        return publishId;
    }

    private void validateMediaUrl(String mediaUrl) {
        try {
            URI prefix = URI.create(verifiedMediaPrefix);
            URI media = URI.create(mediaUrl);
            String path = media.getPath();
            String prefixPath = prefix.getPath();
            String rawPath = media.getRawPath();
            if (!"https".equalsIgnoreCase(prefix.getScheme()) || !"https".equalsIgnoreCase(media.getScheme())
                    || prefix.getHost() == null || !prefix.getHost().equalsIgnoreCase(media.getHost())
                    || prefix.getUserInfo() != null || media.getUserInfo() != null
                    || prefix.getPort() != media.getPort() || prefix.getQuery() != null || prefix.getFragment() != null
                    || media.getFragment() != null || path == null || path.contains("\\")
                    || rawPath == null || rawPath.contains("%")
                    || (prefix.getRawPath() != null && prefix.getRawPath().contains("%"))
                    || path.equals("/..") || path.startsWith("/../") || path.contains("/../") || path.endsWith("/..")
                    || !media.normalize().getPath().equals(path)
                    || (prefixPath != null && !prefixPath.isEmpty() && !"/".equals(prefixPath)
                        && !path.startsWith(prefixPath.endsWith("/") ? prefixPath : prefixPath + "/")
                        && !path.equals(prefixPath))) {
                throw new IllegalArgumentException();
            }
        } catch (RuntimeException e) {
            throw new NotSubmitted("URL media không thuộc đường dẫn TikTok đã xác minh.");
        }
    }

    private Map<?, ?> post(String path, String accessToken, Map<String, Object> body) {
        Map<?, ?> result;
        try {
            result = client.post().uri(BASE + path).contentType(MediaType.APPLICATION_JSON)
                    .headers(headers -> headers.setBearerAuth(accessToken)).body(body).retrieve().body(Map.class);
        } catch (RestClientResponseException e) {
            Map<?, ?> payload = null;
            try { payload = e.getResponseBodyAs(Map.class); } catch (RuntimeException ignored) { }
            if (e.getStatusCode().is4xxClientError() && payload != null
                    && payload.get("error") instanceof Map<?, ?> error && error.get("code") instanceof String code) {
                checkInitRejection(path, code);
            }
            if (payload != null && payload.get("error") instanceof Map<?, ?> error && isScopeError(error.get("code"))) {
                log.warn("TikTok Content Posting requires additional authorization");
                throw new SocialScopeException();
            }
            log.warn("TikTok Content Posting request failed with HTTP status {}", e.getStatusCode().value());
            throw new IllegalStateException("Không thể kết nối TikTok Content Posting");
        } catch (RestClientException e) {
            log.warn("TikTok Content Posting request failed");
            throw new IllegalStateException("Không thể kết nối TikTok Content Posting");
        }
        if (result == null) throw new IllegalStateException("TikTok Content Posting returned no response");
        if (!(result.get("error") instanceof Map<?, ?> error) || !(error.get("code") instanceof String code)) {
            throw new IllegalStateException("TikTok Content Posting response is incomplete");
        }
        if (!"ok".equals(code)) {
            checkInitRejection(path, code);
            if (isScopeError(code)) throw new SocialScopeException();
            log.warn("TikTok Content Posting rejected request (code={})", safeErrorCode(code));
            throw new IllegalStateException("TikTok chưa thể xử lý yêu cầu đăng bài");
        }
        if (!(result.get("data") instanceof Map<?, ?> data)) {
            throw new IllegalStateException("TikTok Content Posting response is incomplete");
        }
        return data;
    }

    private static String safeErrorCode(String code) {
        return code != null && code.matches("[a-zA-Z0-9_]{1,80}") ? code : "unknown";
    }

    private static void checkInitRejection(String path, String code) {
        if (!"content/init/".equals(path) && !"video/init/".equals(path)) return;
        String message = switch (code) {
            case "url_ownership_unverified" -> "TikTok chưa xác minh domain hoặc đường dẫn của tệp.";
            case "unaudited_client_can_only_post_to_private_accounts" ->
                    "TikTok chỉ cho ứng dụng chưa được duyệt đăng lên tài khoản riêng tư.";
            case "scope_not_authorized", "scope_permission_missed", "access_token_invalid" ->
                    "Tài khoản TikTok cần xác thực lại và cấp quyền đăng video.publish.";
            case "privacy_level_option_mismatch" -> "Hãy chọn lại quyền riêng tư do TikTok cung cấp.";
            case "rate_limit_exceeded", "spam_risk_too_many_posts", "spam_risk_too_many_pending_share" ->
                    "TikTok đã giới hạn số yêu cầu đăng. Hãy thử lại sau.";
            case "invalid_param" -> "TikTok từ chối thông tin bài đăng. Hãy kiểm tra lại nội dung và quyền riêng tư.";
            default -> null;
        };
        if (message != null) {
            log.warn("TikTok rejected post initialization (code={})", code);
            throw new NotSubmitted(message);
        }
    }

    private static boolean isScopeError(Object code) {
        return "scope_not_authorized".equals(code) || "scope_permission_missed".equals(code);
    }

    private static String string(Map<?, ?> data, String key) {
        return data.get(key) instanceof String value ? value : null;
    }
}
