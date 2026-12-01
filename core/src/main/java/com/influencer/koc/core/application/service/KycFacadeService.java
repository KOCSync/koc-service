package com.influencer.koc.core.application.service;

import com.influencer.koc.core.application.port.in.GetKycQuery;
import com.influencer.koc.core.application.port.in.ManageKycSessionUseCase;
import com.influencer.koc.core.application.port.in.KycStatusView;
import com.influencer.koc.core.application.port.out.KocProfileRepositoryPort;
import com.influencer.koc.core.application.port.out.KycGatewayPort;
import com.influencer.koc.core.domain.exception.OperationNotPermittedException;
import com.influencer.koc.core.domain.exception.KocProfileNotFoundException;
import com.influencer.koc.core.domain.model.KocProfile;

import java.util.Objects;
import java.util.UUID;

/**
 * Facade KYC của koc-service — domain verify đã tách sang kyc-service
 * (Standalone APIs). Service này chỉ: resolve userId → kocId (hồ sơ local),
 * forward/read qua KycGatewayPort, render view cho client.
 */
public class KycFacadeService implements ManageKycSessionUseCase, GetKycQuery {

    private static final String NOT_STARTED = "NOT_STARTED";

    private final KocProfileRepositoryPort kocProfileRepository;
    private final KycGatewayPort kycGateway;

    public KycFacadeService(KocProfileRepositoryPort kocProfileRepository,
                            KycGatewayPort kycGateway) {
        this.kocProfileRepository = Objects.requireNonNull(kocProfileRepository, "kocProfileRepository");
        this.kycGateway = Objects.requireNonNull(kycGateway, "kycGateway");
    }

    @Override
    public KycStatusView verify(UUID userId, byte[] frontImage, byte[] backImage,
                                byte[] selfieImage) {
        KocProfile profile = loadProfile(userId);
        KycGatewayPort.KycRecord record =
                kycGateway.verify(profile.getId(), userId, frontImage, backImage, selfieImage);
        return toView(record);
    }

    @Override
    public KycStatusView getStatus(UUID userId) {
        KocProfile profile = loadProfile(userId);
        return kycGateway.getRecord(profile.getId())
                .map(KycFacadeService::toView)
                .orElse(new KycStatusView(NOT_STARTED, null, null));
    }

    static void requireApproved(KycGatewayPort kycGateway, UUID kocId) {
        boolean approved = kycGateway.getRecord(kocId)
                .filter(record -> "APPROVED".equals(record.status()))
                .isPresent();
        if (!approved) {
            throw new OperationNotPermittedException(
                    "Bạn cần hoàn tất xác minh danh tính trước khi xác thực tài khoản mạng xã hội.");
        }
    }

    private KocProfile loadProfile(UUID userId) {
        return kocProfileRepository.findByUserId(userId)
                .orElseThrow(() -> new KocProfileNotFoundException("Chưa có hồ sơ KOC — tạo trước khi dùng"));
    }

    /** 1 nguồn sự thật sau tách: kycStatus == status (kyc-service). */
    private static KycStatusView toView(KycGatewayPort.KycRecord record) {
        String status = record.status() == null ? NOT_STARTED : record.status();
        return new KycStatusView(status, record.status(), record.decisionSummary());
    }
}
