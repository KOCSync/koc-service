package com.influencer.koc.core.application.port.out;

import java.util.Optional;
import java.util.UUID;

/**
 * Outbound gọi kyc-service (verification domain đã tách riêng, port 8088) —
 * adapter: {@code infra/kyc/KycServiceAdapter} (X-Internal-Secret).
 *
 * <p>kyc-service là source of truth: status + decisionSummary + documentHash
 * (HMAC CCCD đã verify — không bao giờ plaintext).</p>
 */
public interface KycGatewayPort {

    /**
     * @param status          null khi KOC chưa verify lần nào
     * @param decisionSummary tóm tắt terminal — null nếu chưa có
     * @param documentHash    HMAC CCCD đã verify — null nếu chưa verify
     */
    record KycRecord(String status, String decisionSummary, String documentHash) {
    }

    Optional<KycRecord> getRecord(UUID kocId);

    record HostedSession(String sessionId, String url, String environment, String status) {}

    default HostedSession startSession(UUID kocId) {
        throw new IllegalStateException("Hosted KYC is not configured");
    }

    /** Forward verify (multipart 3 ảnh) sang kyc-service — trả record đã chốt. */
    KycRecord verify(UUID kocId, UUID userId, byte[] frontImage, byte[] backImage,
                     byte[] selfieImage);
}
