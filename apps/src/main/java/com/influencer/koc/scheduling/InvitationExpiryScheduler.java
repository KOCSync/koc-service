package com.influencer.koc.scheduling;

import com.influencer.koc.core.application.service.InvitationQueryService;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * FR-06 / BR-2.2 — System tự chuyển invitation PENDING → EXPIRED khi quá
 * responseDeadline.
 *
 * <p>Đặt ở apps layer vì core bắt buộc không phụ thuộc Spring
 * (xem core/build.gradle).</p>
 */
@Component
public class InvitationExpiryScheduler {

    private final InvitationQueryService invitations;

    public InvitationExpiryScheduler(InvitationQueryService invitations) {
        this.invitations = invitations;
    }

    /** Quét mỗi 60 giây. */
    @Scheduled(fixedRate = 60_000)
    public void expireOverdueInvitations() {
        invitations.expireOverdueInvitations();
    }
}
