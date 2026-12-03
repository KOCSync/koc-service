package com.influencer.koc.api.web;

import com.influencer.koc.core.application.port.in.GetSocialVideoQuery;
import com.influencer.koc.core.domain.exception.BadRequestException;
import com.influencer.koc.core.domain.exception.OperationNotPermittedException;
import com.influencer.koc.core.domain.model.PlatformType;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * BIZ-5 (multi-platform) — endpoint nội bộ cho content-service: bài MXH
 * (TikTok/Facebook/Instagram) của KOC còn tồn tại không (final-verify sau
 * chiến dịch), dùng OAuth token đã linked.
 *
 * <p>Không JWT — chỉ nhận {@code X-Internal-Secret} = secret của koc
 * (pattern {@link InternalProfileController}).</p>
 */
@RestController
@RequestMapping("/api/v1/internal/social")
public class InternalSocialController {

    private final GetSocialVideoQuery query;
    private final byte[] internalSecret;

    public InternalSocialController(GetSocialVideoQuery query,
                                    @Value("${app.internal.secret}") String internalSecret) {
        if (internalSecret == null || internalSecret.isEmpty()) {
            throw new IllegalStateException(
                    "app.internal.secret (KOC_INTERNAL_SECRET) is required for internal endpoints");
        }
        this.query = query;
        this.internalSecret = internalSecret.getBytes(StandardCharsets.UTF_8);
    }

    @GetMapping("/{platform}/videos/{kocId}/{videoId}")
    public Map<String, Object> video(@PathVariable String platform,
                                     @PathVariable UUID kocId,
                                     @PathVariable String videoId,
                                     @RequestHeader(name = "X-Internal-Secret", required = false)
                                     String secret) {
        assertSecret(secret);
        PlatformType type;
        try {
            type = PlatformType.valueOf(platform.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new BadRequestException("Platform không hợp lệ: " + platform);
        }
        GetSocialVideoQuery.VideoInfo info = query.getVideo(kocId, type, videoId);
        // LinkedHashMap — title/description có thể null (Map.of không nhận null).
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("kocId", info.kocId().toString());
        body.put("platform", info.platform());
        body.put("videoId", info.videoId());
        body.put("available", info.available());
        body.put("exists", info.exists());
        body.put("title", info.title());
        body.put("description", info.description());
        body.put("hashtags", info.hashtags());
        body.put("reason", info.reason());
        body.put("viewCount", info.viewCount());
        body.put("likeCount", info.likeCount());
        body.put("commentCount", info.commentCount());
        body.put("shareCount", info.shareCount());
        return body;
    }

    @org.springframework.web.bind.annotation.ExceptionHandler({
            com.influencer.koc.core.domain.exception.SocialReauthorizationException.class,
            com.influencer.koc.core.domain.exception.SocialScopeException.class})
    public org.springframework.http.ResponseEntity<?> authorizationFailure(RuntimeException ex) {
        String reason = ex instanceof com.influencer.koc.core.domain.exception.SocialScopeException
                ? "PERMISSION_REQUIRED" : "REAUTH_REQUIRED";
        return org.springframework.http.ResponseEntity.unprocessableEntity()
                .header("X-Social-Error", reason).header("Cache-Control", "no-store")
                .body(Map.of("code", reason, "message", ex.getMessage()));
    }

    @org.springframework.web.bind.annotation.ExceptionHandler(
            com.influencer.koc.core.domain.exception.YouTubeAuthorizationException.class)
    public org.springframework.http.ResponseEntity<?> youtubeFailure(
            com.influencer.koc.core.domain.exception.YouTubeAuthorizationException ex) {
        return org.springframework.http.ResponseEntity.status(502).header("X-Social-Error", ex.code())
                .header("Cache-Control", "no-store").body(Map.of("code", ex.code(), "message", ex.publicMessage()));
    }

    /** So sánh không theo thời gian (constant-time) để không dò được secret qua timing. */
    private void assertSecret(String secret) {
        if (secret == null
                || !MessageDigest.isEqual(internalSecret, secret.getBytes(StandardCharsets.UTF_8))) {
            throw new OperationNotPermittedException("Invalid internal secret");
        }
    }
}
