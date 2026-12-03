package com.influencer.koc.api.web;

import com.influencer.koc.core.application.service.YouTubePublishingService;
import com.influencer.koc.core.application.port.out.YouTubePublishingPort.*;
import com.influencer.koc.core.domain.exception.OperationNotPermittedException;
import com.influencer.koc.core.domain.exception.BadRequestException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.UUID;

/** Only content-service may transfer a reserved approved draft. No credentials are returned. */
@RestController
@RequestMapping("/api/v1/internal/youtube-posting")
public class InternalYouTubePublishingController {
    private final YouTubePublishingService service;
    private final byte[] secret;
    public InternalYouTubePublishingController(YouTubePublishingService service, @Value("${app.internal.secret}") String secret) {
        if (secret == null || secret.isBlank()) throw new IllegalStateException("Internal secret is required");
        this.service = service; this.secret = secret.getBytes(StandardCharsets.UTF_8);
    }
    public record Request(UUID kocId, UUID accountId, Settings settings, long size,
                          String sessionUrl, long offset, byte[] chunk, String videoId, String startDate, String endDate) {
        @Override public String toString() { return "YouTubeRequest[redacted]"; }
    }
    public record Session(String sessionUrl) { @Override public String toString() { return "YouTubeSession[redacted]"; } }
    public record Rejection(String code, java.time.Instant retryAt) { }

    @PostMapping("/{operation}")
    public ResponseEntity<?> execute(@PathVariable String operation,
            @RequestHeader(name = "X-Internal-Secret", required = false) String supplied, @RequestBody Request r) {
        if (!MessageDigest.isEqual(secret, (supplied == null ? "" : supplied).getBytes(StandardCharsets.UTF_8))) {
            throw new OperationNotPermittedException("Invalid internal secret");
        }
        if (r == null || r.kocId() == null || r.accountId() == null) throw new BadRequestException("Thiếu tài khoản YouTube");
        try {
            Object result = switch (operation) {
                case "check" -> { service.check(r.kocId(), r.accountId()); yield java.util.Map.of("ready", true); }
                case "init" -> new Session(service.initiate(r.kocId(), r.accountId(), r.settings(), r.size()));
                case "probe" -> service.probe(r.kocId(), r.accountId(), r.sessionUrl(), r.size());
                case "chunk" -> service.upload(r.kocId(), r.accountId(), r.sessionUrl(), r.size(), r.offset(), r.chunk());
                case "status" -> service.status(r.kocId(), r.accountId(), r.videoId());
                case "analytics" -> service.analytics(r.kocId(), r.accountId(), r.videoId(), r.startDate(), r.endDate());
                default -> throw new BadRequestException("Thao tác YouTube không hợp lệ");
            };
            return ResponseEntity.ok().header("Cache-Control", "no-store").body(result);
        } catch (Failure e) {
            return ResponseEntity.status(e.code().startsWith("QUOTA_") || "RATE_LIMIT".equals(e.code()) ? 429 : 422)
                    .header("X-YouTube-Error", e.code()).body(new Rejection(e.code(), e.retryAt()));
        }
    }
}
