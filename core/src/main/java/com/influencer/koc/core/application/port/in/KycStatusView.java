package com.influencer.koc.core.application.port.in;

import java.util.UUID;

/**
 * Kết quả đọc/verify KYC của koc-facade — đã aggregate từ kyc-service.
 *
 * @param kycStatus trạng thái KYC ("NOT_STARTED" nếu chưa verify)
 * @param status    trạng thái phiên — đồng bộ với kycStatus (1 nguồn sau tách)
 * @param decisionSummary tóm tắt terminal — null nếu chưa có
 */
public record KycStatusView(String kycStatus, String status, String decisionSummary) {
}
