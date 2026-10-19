package com.influencer.koc.core.application.service;

import com.influencer.koc.core.application.port.in.ManageTaxProfileUseCase;
import com.influencer.koc.core.application.port.out.KycGatewayPort;
import com.influencer.koc.core.application.port.out.TaxProfileRepositoryPort;
import com.influencer.koc.core.domain.exception.BadRequestException;
import com.influencer.koc.core.domain.exception.TaxProfileNotFoundException;
import com.influencer.koc.core.domain.model.TaxProfile;
import com.influencer.koc.core.domain.util.DocumentHash;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Objects;
import java.util.UUID;

/** Hồ sơ thuế — upsert theo kocId (khớp service cũ) + chặn khai gian CCCD (Bước 4). */
public class TaxProfileManagementService implements ManageTaxProfileUseCase {

    private final TaxProfileRepositoryPort repository;
    private final KycGatewayPort kycGateway;
    private final String hmacKey;

    public TaxProfileManagementService(TaxProfileRepositoryPort repository,
                                       KycGatewayPort kycGateway,
                                       String hmacKey) {
        this.repository = Objects.requireNonNull(repository, "repository");
        this.kycGateway = Objects.requireNonNull(kycGateway, "kycGateway");
        if (hmacKey == null || hmacKey.isBlank()) {
            // Fail-fast: thiếu key thì không verify được CCCD — không cho khởi động.
            throw new IllegalStateException(
                    "app.kyc.document-hmac-key (KYC_DOCUMENT_HMAC_KEY) is required");
        }
        this.hmacKey = hmacKey;
    }

    @Override
    public TaxProfile upsertMine(UUID kocId, UpsertCommand command) {
        if (command.idNumber() != null && !command.idNumber().isBlank()) {
            assertMatchesVerifiedDocument(kocId, command.idNumber());
        }
        TaxProfile taxProfile = repository.findByKocId(kocId)
                .orElseGet(() -> TaxProfile.createEmpty(kocId));
        taxProfile.applyPatch(command.taxCode(), command.idNumber(), command.taxResident());
        return repository.save(taxProfile);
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
            throw new BadRequestException(
                    "Số CCCD khai báo không khớp CCCD đã xác thực — khai lại đúng giấy tờ đã dùng xác thực");
        }
    }
}
