package com.influencer.koc.core.application.port.in;

import java.util.UUID;

/** Verify KYC — facade chuyển sang kyc-service (Standalone APIs, verify đồng bộ). */
public interface ManageKycSessionUseCase {

    /**
     * Resolve userId → kocId (hồ sơ local) → forward 3 ảnh sang kyc-service
     * → trả trạng thái đã chốt. KOC đã terminal → 409 KYC_001 (từ kyc-service).
     */
    KycStatusView verify(UUID userId, byte[] frontImage, byte[] backImage, byte[] selfieImage);
}
