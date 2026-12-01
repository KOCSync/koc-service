package com.influencer.koc.api.web;

import com.influencer.koc.core.application.port.in.GetTikTokPostingInfo;
import com.influencer.koc.core.application.port.out.TikTokPostingPort.DirectPostRequest;
import com.influencer.koc.core.application.port.out.TikTokPostingPort.NotSubmitted;
import com.influencer.koc.core.domain.exception.OperationNotPermittedException;
import com.influencer.koc.core.domain.exception.BadRequestException;
import com.influencer.koc.core.domain.exception.SocialAccountNotFoundException;
import org.springframework.http.ResponseEntity;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.UUID;

/** Internal transport only: the caller must authorize media and persist a unique attempt first. */
@RestController
@RequestMapping("/api/v1/internal/tiktok-posting")
public class InternalTikTokPostingController {
    private final GetTikTokPostingInfo posting;
    private final byte[] secret;

    public InternalTikTokPostingController(GetTikTokPostingInfo posting,
                                           @Value("${app.internal.secret}") String secret) {
        if (secret == null || secret.isBlank()) throw new IllegalStateException("Internal secret is required");
        this.posting = posting;
        this.secret = secret.getBytes(StandardCharsets.UTF_8);
    }

    public record InitRequest(UUID kocId, UUID accountId, DirectPostRequest post) { }
    public record InitResponse(String publishId, String rejection) { }

    @PostMapping("/init")
    public ResponseEntity<InitResponse> init(@RequestHeader(name = "X-Internal-Secret", required = false) String supplied,
                             @RequestBody InitRequest request) {
        byte[] actual = supplied == null ? new byte[0] : supplied.getBytes(StandardCharsets.UTF_8);
        if (!MessageDigest.isEqual(secret, actual)) throw new OperationNotPermittedException("Invalid internal secret");
        if (request == null || request.kocId() == null || request.accountId() == null || request.post() == null) {
            throw new IllegalArgumentException("Missing posting request fields");
        }
        try {
            return ResponseEntity.ok(new InitResponse(
                    posting.initDirectPost(request.kocId(), request.accountId(), request.post()), null));
        } catch (NotSubmitted | BadRequestException | OperationNotPermittedException | SocialAccountNotFoundException e) {
            return ResponseEntity.status(422)
                    .header("X-TikTok-Post-Outcome", "not-submitted")
                    .body(new InitResponse(null, e.getMessage()));
        }
    }
}
