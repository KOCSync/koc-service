package com.influencer.koc.core.application.service;

import com.influencer.koc.core.application.port.in.ManageSampleDeliveryUseCase;
import com.influencer.koc.core.application.port.out.KocProfileRepositoryPort;
import com.influencer.koc.core.application.port.out.SampleDeliveryRepositoryPort;
import com.influencer.koc.core.domain.exception.SampleDeliveryNotFoundException;
import com.influencer.koc.core.domain.model.SampleDelivery;
import com.influencer.koc.core.domain.model.SampleDeliveryStatus;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** A5 — Lô hàng mẫu: business tạo, KOC xác nhận nhận + báo bài, scheduler chốt phạt. */
public class SampleDeliveryService implements ManageSampleDeliveryUseCase {

    private final SampleDeliveryRepositoryPort repository;
    private final KocProfileRepositoryPort kocProfiles;
    private final Clock clock;

    public SampleDeliveryService(SampleDeliveryRepositoryPort repository,
                                 KocProfileRepositoryPort kocProfiles,
                                 Clock clock) {
        this.repository = Objects.requireNonNull(repository, "repository");
        this.kocProfiles = Objects.requireNonNull(kocProfiles, "kocProfiles");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    @Override
    public SampleDelivery create(UUID businessUserId, CreateCommand command) {
        int requiredPosts = command.requiredPosts() == null ? 1 : command.requiredPosts();
        SampleDelivery delivery = SampleDelivery.create(
                command.kocId(), businessUserId, command.campaignId(),
                command.productName(), requiredPosts, command.campaignDurationDays(),
                now());
        return repository.save(delivery);
    }

    @Override
    public SampleDelivery receive(UUID userId, UUID id) {
        SampleDelivery delivery = requireOwned(userId, id);
        delivery.receive(now());
        return repository.save(delivery);
    }

    @Override
    public SampleDelivery submitDraft(UUID userId, UUID id, String draftUrl) {
        SampleDelivery delivery = requireOwned(userId, id);
        delivery.submitDraft(draftUrl, now());
        return repository.save(delivery);
    }

    @Override
    public SampleDelivery reviewDraft(UUID businessUserId, UUID id, boolean approved,
                                      String notes) {
        SampleDelivery delivery = requireBusinessOwned(businessUserId, id);
        delivery.reviewDraft(approved, notes, now());
        return repository.save(delivery);
    }

    @Override
    public SampleDelivery reportPost(UUID userId, UUID id, String postUrl) {
        SampleDelivery delivery = requireOwned(userId, id);
        delivery.reportPost(postUrl, now());
        return repository.save(delivery);
    }

    @Override
    public List<SampleDelivery> listMine(UUID userId) {
        return repository.findByKocId(resolveKocId(userId));
    }

    @Override
    public List<SampleDelivery> listByBusiness(UUID businessUserId) {
        return businessUserId == null ? List.of()
                : repository.findByBusinessId(businessUserId);
    }

    @Override
    public List<SampleDelivery> listAll(SampleDeliveryStatus status) {
        return status == null ? repository.findAll() : repository.findByStatus(status);
    }

    @Override
    public int checkOverdue() {
        int breached = 0;
        for (SampleDelivery delivery : repository.findInProgressOverdue(now())) {
            if (delivery.markBreached(now())) {
                repository.save(delivery);
                breached++;
            }
        }
        return breached;
    }

    /** Tra cứu + kiểm tra quyền — không thấy / không thuộc KOC gọi -> 404. */
    private SampleDelivery requireOwned(UUID userId, UUID id) {
        UUID kocId = resolveKocId(userId);
        return repository.findById(id)
                .filter(d -> d.getKocId().equals(kocId))
                .orElseThrow(() -> new SampleDeliveryNotFoundException(
                        "Không tìm thấy lô hàng mẫu"));
    }

    /** Duyệt bản nháp — lô không thuộc business gọi -> 404. */
    private SampleDelivery requireBusinessOwned(UUID businessUserId, UUID id) {
        return repository.findById(id)
                .filter(d -> businessUserId != null && d.getBusinessId().equals(businessUserId))
                .orElseThrow(() -> new SampleDeliveryNotFoundException(
                        "Không tìm thấy lô hàng mẫu"));
    }

    /**
     * KOC gọi bằng userId (JWT sub) nhưng lô hàng lưu theo kocProfileId —
     * đổi trước khi tra cứu (khớp InvitationQueryService).
     */
    private UUID resolveKocId(UUID userId) {
        if (userId == null) {
            return null;
        }
        return kocProfiles.findByUserId(userId)
                .map(profile -> profile.getId())
                .orElse(userId);
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock);
    }
}
