package com.influencer.koc.api.web.dto;

import com.influencer.koc.core.application.port.in.GetInvitationQuery.InvitationView;

import java.time.Instant;
import java.util.UUID;

/** Invitation view (MOCK) — KOC cần xem kiến thức sản phẩm trước khi accept. */
public record InvitationResponse(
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

    public static InvitationResponse from(InvitationView view) {
        return new InvitationResponse(view.id(), view.campaignId(), view.campaignName(),
                view.businessId(), view.businessName(), view.productName(),
                view.productDescription(), view.knowledgeConfirmed(), view.status(),
                view.sentAt(), view.responseDeadline(), view.respondedAt());
    }
}
