package com.influencer.koc.core.application.port.in;

import com.influencer.koc.core.domain.model.SampleDelivery;
import com.influencer.koc.core.domain.model.SampleDeliveryStatus;

import java.util.List;
import java.util.UUID;

/**
 * A5 — Quản lý lô hàng mẫu + nghĩa vụ đăng bài.
 * Business tạo (campaignId lấy từ business khi tạo chiến dịch),
 * KOC xác nhận nhận + báo bài, system chốt BREACHED khi quá hạn.
 */
public interface ManageSampleDeliveryUseCase {

    record CreateCommand(UUID kocId, UUID campaignId, String productName,
                         Integer requiredPosts, int campaignDurationDays) {
    }

    /** Business tạo lô (businessUserId = JWT sub của business). */
    SampleDelivery create(UUID businessUserId, CreateCommand command);

    /** KOC xác nhận đã nhận hàng — AWAITING_CONFIRMATION -> IN_PROGRESS (bước 8). */
    SampleDelivery receive(UUID userId, UUID id);

    /** KOC nộp bản nháp (bước 9) — IN_PROGRESS/DRAFT_CHANGES_REQUESTED -> DRAFT_SUBMITTED. */
    SampleDelivery submitDraft(UUID userId, UUID id, String draftUrl);

    /**
     * Business duyệt bản nháp (bước 10) —
     * approved: DRAFT_SUBMITTED -> READY_TO_PUBLISH; không: -> DRAFT_CHANGES_REQUESTED.
     */
    SampleDelivery reviewDraft(UUID businessUserId, UUID id, boolean approved, String notes);

    /** KOC báo 1 bài đã đăng — đủ bài -> FULFILLED. */
    SampleDelivery reportPost(UUID userId, UUID id, String postUrl);

    /** KOC xem lô của mình. */
    List<SampleDelivery> listMine(UUID userId);

    /** Business xem lô mình đã gửi. */
    List<SampleDelivery> listByBusiness(UUID businessUserId);

    /** ADMIN — toàn bộ, filter optional theo status. */
    List<SampleDelivery> listAll(SampleDeliveryStatus status);

    /** Scheduler — quá publishDeadline chưa đủ bài -> BREACHED. Trả về số bị phạt. */
    int checkOverdue();
}
