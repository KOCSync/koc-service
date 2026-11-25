package com.influencer.koc.core.application.service;

import com.influencer.koc.core.application.port.in.ManageKocProfileUseCase;
import com.influencer.koc.core.application.port.out.IdentityLinkPort;
import com.influencer.koc.core.application.port.out.KocAuditLogPort;
import com.influencer.koc.core.application.port.out.KocProfileRepositoryPort;
import com.influencer.koc.core.application.port.out.RetentionEventOutboxPort;
import com.influencer.koc.core.domain.exception.IdentityLinkException;
import com.influencer.koc.core.domain.exception.KocProfileAlreadyExistsException;
import com.influencer.koc.core.domain.exception.KocProfileNotFoundException;
import com.influencer.koc.core.domain.model.KocAuditEventType;
import com.influencer.koc.core.domain.model.KocAuditLog;
import com.influencer.koc.core.domain.model.KocCodeGenerator;
import com.influencer.koc.core.domain.model.KocProfile;

import java.time.Clock;
import java.util.Objects;
import java.util.UUID;

/** CRUD hồ sơ KOC — logic khớp service cũ (exists check + race catch ở adapter).
 * Mọi thay đổi được ghi append-only vào koc_audit_log. */
public class KocProfileManagementService implements ManageKocProfileUseCase {

    private final KocProfileRepositoryPort repository;
    private final KocAuditLogPort auditLog;
    private final Clock clock;
    private final RetentionEventOutboxPort retentionOutbox;
    private final IdentityLinkPort identityLink;

    public KocProfileManagementService(KocProfileRepositoryPort repository,
                                       KocAuditLogPort auditLog,
                                       Clock clock) {
        this(repository, auditLog, clock, RetentionEventOutboxPort.NO_OP, IdentityLinkPort.NO_OP);
    }

    public KocProfileManagementService(KocProfileRepositoryPort repository,
                                       KocAuditLogPort auditLog,
                                       Clock clock,
                                       RetentionEventOutboxPort retentionOutbox) {
        this(repository, auditLog, clock, retentionOutbox, IdentityLinkPort.NO_OP);
    }

    public KocProfileManagementService(KocProfileRepositoryPort repository,
                                       KocAuditLogPort auditLog,
                                       Clock clock,
                                       RetentionEventOutboxPort retentionOutbox,
                                       IdentityLinkPort identityLink) {
        this.repository = Objects.requireNonNull(repository, "repository");
        this.auditLog = Objects.requireNonNull(auditLog, "auditLog");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.retentionOutbox = Objects.requireNonNull(retentionOutbox, "retentionOutbox");
        this.identityLink = Objects.requireNonNull(identityLink, "identityLink");
    }

    @Override
    public KocProfile create(UUID userId, CreateCommand command) {
        if (repository.existsByUserId(userId)) {
            throw new KocProfileAlreadyExistsException();
        }
        KocProfile profile = KocProfile.create(
                userId,
                KocCodeGenerator.generate(code -> repository.existsByCode(code)),
                command.fullName(), command.bio(), command.category(),
                command.location(), command.baseRate(), command.demographics(),
                command.avatarUrl(), clock.instant());
        // Race (2 request create đồng thời): adapter dịch DataIntegrityViolation -> KOC_003.
        KocProfile saved = repository.save(profile);
        // FC6: gắn koc_profile_id vào user ở identity (claim JWT). Fail-closed: không gắn được thì huỷ hồ sơ
        // vừa tạo để KOC tạo lại — tránh hồ sơ "mồ côi" mà token không bao giờ có koc_profile_id.
        try {
            identityLink.linkKocProfile(userId, saved.getId());
        } catch (IdentityLinkException e) {
            repository.deleteById(saved.getId());
            throw e;
        }
        auditLog.append(KocAuditLog.append(saved.getId(),
                KocAuditLog.ENTITY_KOC_PROFILE, saved.getId(),
                KocAuditEventType.PROFILE_CREATED, null, null, userId,
                KocAuditLog.json("category", saved.getCategory(),
                        "location", saved.getLocation()),
                clock.instant()));
        return saved;
    }

    @Override
    public KocProfile updateMine(UUID userId, UpdateCommand command) {
        KocProfile profile = repository.findByUserId(userId)
                .orElseThrow(() -> new KocProfileNotFoundException("Chưa có hồ sơ KOC — tạo trước khi dùng"));
        profile.applyPatch(
                command.fullName(), command.bio(), command.category(),
                command.location(), command.baseRate(), command.demographics(),
                command.avatarUrl(), clock.instant());
        KocProfile saved = repository.save(profile);
        auditLog.append(KocAuditLog.append(saved.getId(),
                KocAuditLog.ENTITY_KOC_PROFILE, saved.getId(),
                KocAuditEventType.PROFILE_UPDATED, null, null, userId,
                KocAuditLog.json("category", saved.getCategory(),
                        "location", saved.getLocation()),
                clock.instant()));
        return saved;
    }

    /**
     * Chống gian lận — content-service báo kết quả final-verify sau chiến dịch
     * (internal call) → cập nhật reputation_score KOC + ghi audit.
     */
    public KocProfile updateReputation(java.util.UUID kocId,
                                       java.math.BigDecimal engagementRate,
                                       boolean passed) {
        KocProfile profile = repository.findById(kocId)
                .orElseThrow(() -> new KocProfileNotFoundException("Không tìm thấy KOC " + kocId));
        java.math.BigDecimal before = profile.getReputationScore();
        profile.acceptReputationSignal(engagementRate, passed, clock.instant());
        KocProfile saved = repository.save(profile);
        auditLog.append(KocAuditLog.append(saved.getId(),
                KocAuditLog.ENTITY_KOC_PROFILE, saved.getId(),
                KocAuditEventType.REPUTATION_UPDATED,
                before.toPlainString(), saved.getReputationScore().toPlainString(), null,
                KocAuditLog.json("engagementRate", engagementRate == null
                                ? null : engagementRate.toPlainString(),
                        "passed", passed, "actor", "CONTENT_SERVICE"),
                clock.instant()));
        return saved;
    }

    @Override
    public void delete(UUID id) {
        if (!repository.existsById(id)) {
            throw new KocProfileNotFoundException("KocProfile not found with id: '" + id + "'");
        }
        repository.deleteById(id);
        auditLog.append(KocAuditLog.append(id,
                KocAuditLog.ENTITY_KOC_PROFILE, id,
                KocAuditEventType.PROFILE_DELETED, null, null, null,
                KocAuditLog.json("reason", "DELETE_PROFILE"),
                clock.instant()));
        retentionOutbox.profileDeleted(id, clock.instant());
    }
}
