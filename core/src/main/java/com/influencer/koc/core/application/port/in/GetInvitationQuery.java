package com.influencer.koc.core.application.port.in;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * KOC xem danh sách / chi tiết lời mời hợp tác.
 *
 * <p>MOCK: invitation thật thuộc campaign-service (chưa làm) — service này
 * trả dữ liệu giả + giữ trạng thái accept/confirm trong RAM để demo
 * KOC xem → xác nhận kiến thức sản phẩm → accept.</p>
 */
public interface GetInvitationQuery {

    /**
     * View invitation cho KOC — gồm kiến thức sản phẩm (productName /
     * productDescription) KOC cần xác nhận trước khi accept.
     */
    record InvitationView(
            UUID id,
            UUID campaignId,
            String campaignName,
            UUID businessId,
            String businessName,
            String productName,
            String productDescription,
            boolean knowledgeConfirmed,
            String status,
            Instant sentAt,
            Instant responseDeadline,
            Instant respondedAt) {
    }

    List<InvitationView> list(UUID kocId, int page, int size);

    InvitationView getById(UUID kocId, UUID invitationId);

    /**
     * FR-06 — Business theo dõi các lời mời mình đã gửi (paged).
     * Chỉ trả invitation do chính {@code businessId} tạo.
     */
    List<InvitationView> listByBusiness(UUID businessId, int page, int size);
}
