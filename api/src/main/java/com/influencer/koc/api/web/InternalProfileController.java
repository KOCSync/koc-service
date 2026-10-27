package com.influencer.koc.api.web;

import com.influencer.koc.core.application.port.out.KocProfileRepositoryPort;
import com.influencer.koc.core.domain.exception.KocProfileNotFoundException;
import com.influencer.koc.core.domain.exception.OperationNotPermittedException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;
import java.util.UUID;

/**
 * Endpoint nội bộ cho content-service: đổi userId (JWT sub) → kocProfileId,
 * dùng khi KOC xác nhận nhận hàng (FR-10) — shipment lưu koc_profiles.id
 * nhưng JWT chỉ có identity.users.id.
 *
 * <p>Không JWT — chỉ nhận {@code X-Internal-Secret} = secret của koc
 * ({@code KOC_INTERNAL_SECRET}, caller gửi kèm khi gọi).</p>
 */
@RestController
@RequestMapping("/api/v1/internal")
public class InternalProfileController {

    private final KocProfileRepositoryPort profiles;
    private final byte[] internalSecret;

    public InternalProfileController(KocProfileRepositoryPort profiles,
                                     @Value("${app.internal.secret}") String internalSecret) {
        if (internalSecret == null || internalSecret.isEmpty()) {
            // Fail-fast: thiếu secret thì internal endpoint mở toang — không cho khởi động.
            throw new IllegalStateException(
                    "app.internal.secret (KOC_INTERNAL_SECRET) is required for internal endpoints");
        }
        this.profiles = profiles;
        this.internalSecret = internalSecret.getBytes(StandardCharsets.UTF_8);
    }

    @GetMapping("/koc-profiles/by-user-id/{userId}")
    public Map<String, Object> byUserId(@PathVariable UUID userId,
                                        @RequestHeader(name = "X-Internal-Secret", required = false)
                                        String secret) {
        assertSecret(secret);
        var profile = profiles.findByUserId(userId)
                .orElseThrow(() -> new KocProfileNotFoundException("userId " + userId));
        return Map.of("kocId", profile.getId());
    }

    /** So sánh không theo thời gian (constant-time) để không dò được secret qua timing. */
    private void assertSecret(String secret) {
        if (secret == null
                || !MessageDigest.isEqual(internalSecret, secret.getBytes(StandardCharsets.UTF_8))) {
            throw new OperationNotPermittedException("Invalid internal secret");
        }
    }
}
