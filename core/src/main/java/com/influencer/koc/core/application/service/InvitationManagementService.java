package com.influencer.koc.core.application.service;

import com.influencer.koc.core.application.port.in.GetInvitationQuery.InvitationView;
import com.influencer.koc.core.application.port.in.ManageInvitationUseCase;
import com.influencer.koc.core.application.port.out.KocProfileRepositoryPort;
import com.influencer.koc.core.domain.exception.BadRequestException;
import com.influencer.koc.core.domain.exception.KocProfileNotFoundException;
import com.influencer.koc.core.domain.exception.OperationNotPermittedException;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

/**
 * FR-06 — Business gửi / huỷ lời mời hợp tác.
 *
 * <p>Gate BR-0.1 (phần hồ sơ): KOC phải có hồ sơ hoàn thiện trước khi nhận
 * invitation. Phần "có account MXH + KYC APPROVED" do campaign-service kiểm tra
 * khi nó sở hữu invitations thật.</p>
 *
 * <p>MOCK: store in-memory của {@link InvitationQueryService} — invitation thật
 * thuộc campaign-service (chưa làm).</p>
 */
public class InvitationManagementService implements ManageInvitationUseCase {

    private static final Duration DEFAULT_DEADLINE = Duration.ofDays(7);

    private final InvitationQueryService invitations;
    private final KocProfileRepositoryPort kocProfiles;
    private final Clock clock;

    public InvitationManagementService(InvitationQueryService invitations,
                                       KocProfileRepositoryPort kocProfiles,
                                       Clock clock) {
        this.invitations = Objects.requireNonNull(invitations, "invitations");
        this.kocProfiles = Objects.requireNonNull(kocProfiles, "kocProfiles");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    @Override
    public InvitationView send(UUID businessId, SendCommand command) {
        Objects.requireNonNull(command, "command");
        if (command.kocId() == null) {
            throw new BadRequestException("kocId là bắt buộc khi gửi lời mời");
        }
        if (command.campaignId() == null) {
            throw new BadRequestException("campaignId là bắt buộc khi gửi lời mời");
        }

        var profile = kocProfiles.findById(command.kocId())
                .orElseThrow(() -> new KocProfileNotFoundException(
                        "Không tìm thấy hồ sơ KOC với id: '" + command.kocId() + "'"));
        if (!profile.isProfileCompleted()) {
            throw new OperationNotPermittedException(
                    "Hồ sơ KOC chưa hoàn thiện — không thể gửi lời mời hợp tác (BR-0.1)");
        }

        Instant now = clock.instant();
        Instant deadline = command.responseDeadline();
        if (deadline == null) {
            deadline = now.plus(DEFAULT_DEADLINE);
        } else if (!deadline.isAfter(now)) {
            throw new BadRequestException("responseDeadline phải sau thời điểm hiện tại");
        }

        String campaignName = isBlank(command.campaignName())
                ? "Chiến dịch " + shortId(command.campaignId())
                : command.campaignName().trim();

        return invitations.create(
                command.kocId(), businessId, command.campaignId(),
                campaignName,
                command.businessName() == null ? null : command.businessName().trim(),
                command.productName(),
                command.productDescription(),
                now, deadline).toView();
    }

    @Override
    public InvitationView cancel(UUID businessId, UUID invitationId) {
        var invitation = invitations.requireOwnedByBusiness(businessId, invitationId);
        if (!InvitationQueryService.STATUS_PENDING.equals(invitation.status)) {
            throw new BadRequestException("Chỉ huỷ được invitation đang chờ phản hồi");
        }
        invitation.status = InvitationQueryService.STATUS_CANCELLED;
        invitation.respondedAt = clock.instant();
        return invitation.toView();
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String shortId(UUID id) {
        return id.toString().substring(0, 8).toUpperCase(Locale.ROOT);
    }
}
