package com.influencer.koc.core.application.port.out;

import java.util.UUID;

/**
 * R9 — cho phép koc-service hỏi content-service xem KOC có post TikTok
 * VERIFIED đang chờ final-verify không (để chặn unlink TikTok trốn kiểm tra).
 */
public interface PendingFinalVerifyPort {

    /**
     * @return true nếu KOC có ≥1 published_post VERIFIED + finalVerifiedAt IS NULL
     *         (đang chờ final-verify cuối chiến dịch).
     */
    boolean hasPending(UUID kocId);
}