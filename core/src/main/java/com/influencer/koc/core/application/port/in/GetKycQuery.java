package com.influencer.koc.core.application.port.in;

import java.util.UUID;

/** Đọc trạng thái KYC của KOC đang đăng nhập (aggregate từ kyc-service). */
public interface GetKycQuery {

    KycStatusView getStatus(UUID userId);
}
