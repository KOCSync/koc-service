package com.influencer.koc.api.web;

import com.influencer.koc.core.application.port.in.GetTikTokVideoQuery;
import com.influencer.koc.core.domain.exception.OperationNotPermittedException;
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
 * BIZ-5 — endpoint nội bộ cho content-service: video TikTok của KOC còn tồn tại
 * không (final-verify sau chiến dịch), dùng OAuth token đã linked.
 *
 * <p>Không JWT — chỉ nhận {@code X-Internal-Secret} = secret của koc
 * (pattern {@link InternalProfileController}).</p>
 */
@RestController
@RequestMapping("/api/v1/internal/tiktok")
public class InternalTikTokController {

    private final GetTikTokVideoQuery query;
    private final byte[] internalSecret;

    public InternalTikTokController(GetTikTokVideoQuery query,
                                     @Value("${app.internal.secret}") String internalSecret) {
        if (internalSecret == null || internalSecret.isEmpty()) {
            throw new IllegalStateException(
                    "app.internal.secret (KOC_INTERNAL_SECRET) is required for internal endpoints");
        }
        this.query = query;
        this.internalSecret = internalSecret.getBytes(StandardCharsets.UTF_8);
    }

    @GetMapping("/videos/{kocId}/{videoId}")
    public Map<String, Object> video(@PathVariable UUID kocId,
                                     @PathVariable String videoId,
                                     @RequestHeader(name = "X-Internal-Secret", required = false)
                                     String secret) {
        assertSecret(secret);
        GetTikTokVideoQuery.VideoInfo info = query.getVideo(kocId, videoId);
        // LinkedHashMap — title/description có thể null (Map.of không nhận null).
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("kocId", info.kocId().toString());
        body.put("videoId", info.videoId());
        body.put("available", info.available());
        body.put("exists", info.exists());
        body.put("title", info.title());
        body.put("description", info.description());
        body.put("hashtags", info.hashtags());
        body.put("reason", info.reason());
        return body;
    }

    /** So sánh không theo thời gian (constant-time) để không dò được secret qua timing. */
    private void assertSecret(String secret) {
        if (secret == null
                || !MessageDigest.isEqual(internalSecret, secret.getBytes(StandardCharsets.UTF_8))) {
            throw new OperationNotPermittedException("Invalid internal secret");
        }
    }
}
