package com.influencer.koc.core.application.service;

import com.influencer.koc.core.application.port.in.ManageTaxProfileUseCase;
import com.influencer.koc.core.application.port.out.KocAuditLogPort;
import com.influencer.koc.core.application.port.out.KycGatewayPort;
import com.influencer.koc.core.application.port.out.TaxProfileRepositoryPort;
import com.influencer.koc.core.domain.exception.BadRequestException;
import com.influencer.koc.core.domain.exception.TaxProfileNotFoundException;
import com.influencer.koc.core.domain.model.KocAuditEventType;
import com.influencer.koc.core.domain.model.KocAuditLog;
import com.influencer.koc.core.domain.model.TaxProfile;
import com.influencer.koc.core.domain.util.DocumentHash;
import com.influencer.koc.core.domain.util.TaxIdentifiers;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/** Hồ sơ thuế — upsert theo kocId (khớp service cũ) + chặn khai gian CCCD (Bước 4).
 * Mỗi lần lưu và mọi lần chặn khai gian được ghi append-only vào koc_audit_log. */
public class TaxProfileManagementService implements ManageTaxProfileUseCase {

    private final TaxProfileRepositoryPort repository;
    private final KycGatewayPort kycGateway;
    private final KocAuditLogPort auditLog;
    private final String hmacKey;

    public TaxProfileManagementService(TaxProfileRepositoryPort repository,
                                       KycGatewayPort kycGateway,
                                       KocAuditLogPort auditLog,
                                       String hmacKey) {
        this.repository = Objects.requireNonNull(repository, "repository");
        this.kycGateway = Objects.requireNonNull(kycGateway, "kycGateway");
        this.auditLog = Objects.requireNonNull(auditLog, "auditLog");
        if (hmacKey == null || hmacKey.isBlank()) {
            // Fail-fast: thiếu key thì không verify được CCCD — không cho khởi động.
            throw new IllegalStateException(
                    "app.kyc.document-hmac-key (KYC_DOCUMENT_HMAC_KEY) is required");
        }
        this.hmacKey = hmacKey;
    }

    @Override
    public TaxProfile upsertMine(UUID kocId, UpsertCommand command) {
        // Trim trước khi kiểm định dạng; blank → null = giữ nguyên (patch).
        String taxCode = TaxIdentifiers.normalize(command.taxCode());
        String idNumber = TaxIdentifiers.normalize(command.idNumber());
        TaxIdentifiers.requireValidTaxCode(taxCode);
        TaxIdentifiers.requireValidIdNumber(idNumber);
        if (idNumber != null) {
            assertMatchesVerifiedDocument(kocId, idNumber);
        }
        Optional<TaxProfile> existing = repository.findByKocId(kocId);
        TaxProfile taxProfile = existing.orElseGet(() -> TaxProfile.createEmpty(kocId));
        taxProfile.applyPatch(taxCode, idNumber, command.taxResident());
        TaxProfile saved = repository.save(taxProfile);
        auditLog.append(KocAuditLog.append(kocId,
                KocAuditLog.ENTITY_TAX_PROFILE, saved.getKocId(),
                KocAuditEventType.TAX_PROFILE_SAVED,
                existing.isPresent() ? "EXISTED" : null, "SAVED", kocId,
                KocAuditLog.json("hasTaxCode", taxCode != null,
                        "hasIdNumber", idNumber != null),
                java.time.Instant.now()));
        return saved;
    }

    @Override
    public TaxProfile getByKocId(UUID kocId) {
        return repository.findByKocId(kocId)
                .orElseThrow(() -> new TaxProfileNotFoundException("Chưa có hồ sơ thuế — khai báo trước khi dùng"));
    }

    /**
     * Bước 4: chặn khai gian — KOC đã KYC (kyc-service có hash) mà số CCCD khai
     * báo lệch với CCCD đã verify → 400. Chưa KYC (không có record/hash) → bỏ qua.
     * So sánh constant-time.
     */
    private void assertMatchesVerifiedDocument(UUID kocId, String idNumber) {
        String verifiedHash = kycGateway.getRecord(kocId)
                .map(KycGatewayPort.KycRecord::documentHash)
                .orElse(null);
        if (verifiedHash == null || verifiedHash.isBlank()) {
            return; // chưa KYC → chưa có gì để so
        }
        String hash = DocumentHash.of(idNumber, hmacKey);
        if (hash == null) {
            return;
        }
        boolean matched = MessageDigest.isEqual(
                hash.getBytes(StandardCharsets.UTF_8),
                verifiedHash.getBytes(StandardCharsets.UTF_8));
        if (!matched) {
            auditLog.append(KocAuditLog.append(kocId,
                    KocAuditLog.ENTITY_TAX_PROFILE, kocId,
                    KocAuditEventType.ERROR, null, "REJECTED", kocId,
                    KocAuditLog.json("reason", "DOCUMENT_MISMATCH"),
                    java.time.Instant.now()));
            throw new BadRequestException(
                    "Số CCCD khai báo không khớp CCCD đã xác thực — khai lại đúng giấy tờ đã dùng xác thực");
        }
    }
}
