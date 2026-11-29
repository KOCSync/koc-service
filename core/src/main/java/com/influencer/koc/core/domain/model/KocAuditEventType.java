package com.influencer.koc.core.domain.model;

/**
 * Loại event ghi vào koc_audit_log (append-only, style audit_logs ERD mục 10 —
 * mẫu theo kyc_audit_log của kyc-service).
 */
public enum KocAuditEventType {
    SOCIAL_PLATFORM_UPDATED,

    /** Tạo hồ sơ KOC mới. */
    PROFILE_CREATED,
    /** Cập nhật hồ sơ KOC (patch một/nhiều field). */
    PROFILE_UPDATED,
    /** Xoá hồ sơ KOC. */
    PROFILE_DELETED,

    /** KOC thêm tài khoản MXH luồng tự khai (handle, không có số liệu). */
    SOCIAL_ACCOUNT_CREATED,
    /** KOC sửa handle tài khoản MXH. */
    SOCIAL_ACCOUNT_UPDATED,
    /** KOC/ADMIN huỷ liên kết tài khoản MXH. */
    SOCIAL_ACCOUNT_DELETED,
    /** ADMIN verify thủ công tài khoản MXH. */
    SOCIAL_ACCOUNT_VERIFIED,
    /** R9: chặn huỷ liên kết TikTok khi còn bài đang chờ final-verify. */
    SOCIAL_UNLINK_BLOCKED,

    /** OAuth callback thành công — số liệu follower/engagement được ghi (fix A1). */
    OAUTH_COMPLETED,
    /** Re-verify thành công qua token đã lưu (fix A4). */
    OAUTH_REVERIFIED,

    /** Lưu hồ sơ thuế (tạo mới hoặc cập nhật). */
    TAX_PROFILE_SAVED,

    /** Lưu tài khoản ngân hàng nhận thù lao (không ghi số tài khoản). */
    PAYOUT_ACCOUNT_SAVED,

    /** Chống gian lận — reputation_score thay đổi theo kết quả final-verify bài đăng. */
    REPUTATION_UPDATED,

    /** Mọi lỗi nghiệp vụ đáng chú ý (token hết hạn, CCCD lệch, lỗi platform API...). */
    ERROR
}
