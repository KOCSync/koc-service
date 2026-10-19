package com.influencer.koc.core.domain.model;

/** Trạng thái SampleDelivery — luồng A5 chống KOC nhận hàng không đăng. */
public enum SampleDeliveryStatus {

    /** Business đã tạo + gửi hàng — chờ KOC xác nhận đã nhận. */
    AWAITING_CONFIRMATION,

    /** KOC xác nhận nhận — đang trong thời gian chiến dịch, phải đăng bài. */
    IN_PROGRESS,

    /** Đã báo đủ số bài bắt buộc trước publishDeadline. */
    FULFILLED,

    /** Quá publishDeadline mà chưa đủ bài — ghi nhận vi phạm. */
    BREACHED
}
