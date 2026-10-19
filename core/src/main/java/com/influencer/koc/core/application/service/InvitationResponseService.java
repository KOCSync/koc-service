package com.influencer.koc.core.application.service;

import com.influencer.koc.core.application.port.in.GetInvitationQuery.InvitationView;
import com.influencer.koc.core.application.port.in.RespondInvitationUseCase;
import com.influencer.koc.core.domain.exception.BadRequestException;
import com.influencer.koc.core.domain.exception.OperationNotPermittedException;

import java.time.Clock;
import java.util.Objects;
import java.util.UUID;

/**
 * KOC phản hồi invitation (MOCK) — rule chính: "KOC cần có kiến thức về
 * sản phẩm" → phải confirm-knowledge trước, accept bị 403 nếu chưa.
 */
public class InvitationResponseService implements RespondInvitationUseCase {

    private final InvitationQueryService invitations;
    private final Clock clock;

    public InvitationResponseService(InvitationQueryService invitations, Clock clock) {
        this.invitations = Objects.requireNonNull(invitations, "invitations");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    @Override
    public InvitationView confirmKnowledge(UUID kocId, UUID invitationId) {
        InvitationQueryService.MockInvitation invitation =
                invitations.requireOwned(kocId, invitationId);
        assertPending(invitation);
        invitation.knowledgeConfirmed = true;
        return invitation.toView();
    }

    @Override
    public InvitationView accept(UUID kocId, UUID invitationId) {
        InvitationQueryService.MockInvitation invitation =
                invitations.requireOwned(kocId, invitationId);
        assertPending(invitation);
        if (!invitation.knowledgeConfirmed) {
            throw new OperationNotPermittedException(
                    "Cần xác nhận kiến thức sản phẩm trước khi accept invitation");
        }
        invitation.status = InvitationQueryService.STATUS_ACCEPTED;
        invitation.respondedAt = clock.instant();
        return invitation.toView();
    }

    @Override
    public InvitationView reject(UUID kocId, UUID invitationId) {
        InvitationQueryService.MockInvitation invitation =
                invitations.requireOwned(kocId, invitationId);
        assertPending(invitation);
        invitation.status = InvitationQueryService.STATUS_REJECTED;
        invitation.respondedAt = clock.instant();
        return invitation.toView();
    }

    private static void assertPending(InvitationQueryService.MockInvitation invitation) {
        if (!InvitationQueryService.STATUS_PENDING.equals(invitation.status)) {
            throw new BadRequestException("Invitation đã được xử lý trước đó");
        }
    }
}
