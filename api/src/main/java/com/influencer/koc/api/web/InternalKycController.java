package com.influencer.koc.api.web;

import com.influencer.koc.core.application.port.out.KocProfileRepositoryPort;
import com.influencer.koc.core.application.port.out.KycGatewayPort;
import com.influencer.koc.core.application.port.out.SocialAccountRepositoryPort;
import com.influencer.koc.core.application.port.out.TaxProfileRepositoryPort;
import com.influencer.koc.core.domain.exception.KocProfileNotFoundException;
import com.influencer.koc.core.domain.exception.OperationNotPermittedException;
import com.influencer.koc.core.domain.model.KocProfile;
import com.influencer.koc.core.domain.util.DocumentHash;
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
 * Endpoint nội bộ cho business-service (gate BR-0.1) và kyc-service (tax hash):
 * GET /koc-profiles/{id}/kyc-status — aggregate local (profileCompleted, social)
 * + kyc-service (kycStatus, documentHash → documentMatched).
 * GET /koc-profiles/{id}/tax-id-hash — HMAC tax id cho kyc-service đối chiếu.
 * Không JWT — chỉ nhận {@code X-Internal-Secret} = secret của koc
 * ({@code KOC_INTERNAL_SECRET}, caller gửi kèm khi gọi).
 */
@RestController
@RequestMapping("/api/v1/internal")
public class InternalKycController {

    private static final String NOT_STARTED = "NOT_STARTED";

    private final KocProfileRepositoryPort profiles;
    private final SocialAccountRepositoryPort socialAccounts;
    private final TaxProfileRepositoryPort taxProfiles;
    private final KycGatewayPort kycGateway;
    private final byte[] internalSecret;
    private final String documentHmacKey;

    public InternalKycController(KocProfileRepositoryPort profiles,
                                 SocialAccountRepositoryPort socialAccounts,
                                 TaxProfileRepositoryPort taxProfiles,
                                 KycGatewayPort kycGateway,
                                 @Value("${app.internal.secret}") String internalSecret,
                                 @Value("${app.kyc.document-hmac-key:}") String documentHmacKey) {
        if (internalSecret == null || internalSecret.isEmpty()) {
            // Fail-fast: thiếu secret thì internal endpoint mở toang — không cho khởi động.
            throw new IllegalStateException(
                    "app.internal.secret (KOC_INTERNAL_SECRET) is required for internal endpoints");
        }
        if (documentHmacKey == null || documentHmacKey.isBlank()) {
            // Fail-fast: thiếu key thì không đối chiếu được CCCD.
            throw new IllegalStateException(
                    "app.kyc.document-hmac-key (KYC_DOCUMENT_HMAC_KEY) is required");
        }
        this.profiles = profiles;
        this.socialAccounts = socialAccounts;
        this.taxProfiles = taxProfiles;
        this.kycGateway = kycGateway;
        this.internalSecret = internalSecret.getBytes(StandardCharsets.UTF_8);
        this.documentHmacKey = documentHmacKey;
    }

    /** Gate BR-0.1: kycStatus + profileCompleted + socialAccountCount + documentMatched. */
    @GetMapping("/koc-profiles/{id}/kyc-status")
    public Map<String, Object> kycStatus(@PathVariable UUID id,
                                         @RequestHeader(name = "X-Internal-Secret", required = false)
                                         String secret) {
        assertSecret(secret);
        var profile = profiles.findById(id)
                .orElseThrow(() -> new KocProfileNotFoundException(id.toString()));
        String verifiedHash = kycGateway.getRecord(id)
                .map(KycGatewayPort.KycRecord::documentHash)
                .orElse(null);
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("kocId", id);
        response.put("kycStatus", kycStatusOf(id));
        response.put("profileCompleted", profile.isProfileCompleted());
        response.put("socialAccountCount", socialAccounts.findByKocId(id).size());
        response.put("documentMatched", computeDocumentMatched(id, verifiedHash));
        return response;
    }

    /**
     * Cho kyc-service lấy HMAC tax id đối chiếu với CCCD đã verify
     * (trả hash, KHÔNG bao giờ plaintext).
     */
    @GetMapping("/koc-profiles/{id}/tax-id-hash")
    public Map<String, Object> taxIdHash(@PathVariable UUID id,
                                         @RequestHeader(name = "X-Internal-Secret", required = false)
                                         String secret) {
        assertSecret(secret);
        var tax = taxProfiles.findByKocId(id).orElse(null);
        String hash = (tax == null || tax.getIdNumber() == null || tax.getIdNumber().isBlank())
                ? null
                : DocumentHash.of(tax.getIdNumber(), documentHmacKey);
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("kocId", id);
        response.put("hash", hash);
        return response;
    }

    /** Status từ kyc-service (source of truth) — chưa verify → NOT_STARTED. */
    private String kycStatusOf(UUID kocId) {
        return kycGateway.getRecord(kocId)
                .map(KycGatewayPort.KycRecord::status)
                .filter(status -> status != null && !status.isBlank())
                .orElse(NOT_STARTED);
    }

    /**
     * So hash thuế khai báo với hash CCCD đã verify (từ kyc-service): cả hai có
     * → true/false; thiếu (chưa KYC hoặc chưa khai thuế) → null (không chặn).
     */
    private Boolean computeDocumentMatched(UUID kocId, String verifiedHash) {
        if (verifiedHash == null || verifiedHash.isBlank()) {
            return null; // chưa KYC → chưa có hash để so
        }
        var tax = taxProfiles.findByKocId(kocId).orElse(null);
        if (tax == null || tax.getIdNumber() == null || tax.getIdNumber().isBlank()) {
            return null; // chưa khai thuế → không có gì để so
        }
        String hash = DocumentHash.of(tax.getIdNumber(), documentHmacKey);
        if (hash == null) {
            return null;
        }
        return MessageDigest.isEqual(
                hash.getBytes(StandardCharsets.UTF_8),
                verifiedHash.getBytes(StandardCharsets.UTF_8));
    }

    /** So sánh không theo thời gian (constant-time) để không dò được secret qua timing. */
    private void assertSecret(String secret) {
        if (secret == null
                || !MessageDigest.isEqual(internalSecret, secret.getBytes(StandardCharsets.UTF_8))) {
            throw new OperationNotPermittedException("Invalid internal secret");
        }
    }
}
