package com.influencer.koc.core.domain.model;

/** Trạng thái SampleDelivery — luồng A5 theo doc chiến dịch (bước 7→11). */
public enum SampleDeliveryStatus {

    /** Business đã tạo + gửi hàng — chờ KOC xác nhận đã nhận (bước 7→8). */
    AWAITING_CONFIRMATION,

    /** KOC xác nhận nhận — chờ KOC nộp bản nháp (bước 8→9). */
    IN_PROGRESS,

    /** KOC đã nộp bản nháp — chờ Business duyệt (bước 9→10). */
    DRAFT_SUBMITTED,

    /** Business yêu cầu sửa bản nháp — quay lại bước 9. */
    DRAFT_CHANGES_REQUESTED,

    /** Bản nháp đã được duyệt — KOC được phép đăng bài (bước 10→11). */
    READY_TO_PUBLISH,

    /** Đã báo đủ số bài bắt buộc trước publishDeadline. */
    FULFILLED,

    /** Quá publishDeadline mà chưa đủ bài — ghi nhận vi phạm. */
    BREACHED
}
