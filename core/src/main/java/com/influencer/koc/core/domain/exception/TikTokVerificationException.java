package com.influencer.koc.core.domain.exception;

/**
 * R9 — KOC unlink TikTok / không có OAuth token khi final-verify.
 * Không phải lỗi kỹ thuật: caller (content-service) phải đánh FAIL thay vì skip.
 */
public class TikTokVerificationException extends DomainException {

    public TikTokVerificationException(String reason) {
        super("Không thể xác minh video TikTok: " + reason);
    }
}