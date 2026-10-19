package com.influencer.koc.core.application.port.in;

import com.influencer.koc.core.application.port.in.GetInvitationQuery.InvitationView;

import java.time.Instant;
import java.util.UUID;

/**
 * FR-06 — Business gửi / huỷ lời mời hợp tác tới KOC.
 *
 * <p>MOCK: invitation thật thuộc campaign-service (chưa làm) — use case này
 * chạy trên in-memory store của koc-service để demo đầy đủ vòng đời
 * send → theo dõi → KOC phản hồi / huỷ / hết hạn.</p>
 *
 * <p>Quyền gọi endpoint nằm ở api layer (@PreAuthorize).</p>
 */
public interface ManageInvitationUseCase {

    /**
     * Lệnh gửi lời mời — {@code responseDeadline} null = mặc định 7 ngày.
     * {@code productName}/{@code productDescription} là "kiến thức sản phẩm"
     * KOC phải xác nhận trước khi accept (confirm-knowledge gate).
     */
    record SendCommand(UUID campaignId,
                       UUID kocId,
                       String campaignName,
                       String businessName,
                       String productName,
                       String productDescription,
                       Instant responseDeadline) {
    }

    /** Gửi lời mời — 404 nếu KOC không tồn tại, 403 nếu hồ sơ chưa hoàn thiện (BR-0.1). */
    InvitationView send(UUID businessId, SendCommand command);

    /** Huỷ lời mời — chỉ được huỷ khi đang PENDING (BR-2.2: quá hạn thì System tự hết hạn). */
    InvitationView cancel(UUID businessId, UUID invitationId);
}
