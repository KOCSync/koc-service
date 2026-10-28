package com.influencer.koc.core.application.service;

import com.influencer.koc.core.application.port.in.ManageKocProfileUseCase;
import com.influencer.koc.core.application.port.out.KocAuditLogPort;
import com.influencer.koc.core.application.port.out.KocProfileRepositoryPort;
import com.influencer.koc.core.domain.exception.KocProfileAlreadyExistsException;
import com.influencer.koc.core.domain.exception.KocProfileNotFoundException;
import com.influencer.koc.core.domain.model.KocAuditEventType;
import com.influencer.koc.core.domain.model.KocAuditLog;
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

    public KocProfileManagementService(KocProfileRepositoryPort repository,
                                       KocAuditLogPort auditLog,
                                       Clock clock) {
        this.repository = Objects.requireNonNull(repository, "repository");
        this.auditLog = Objects.requireNonNull(auditLog, "auditLog");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    @Override
    public KocProfile create(UUID userId, CreateCommand command) {
        if (repository.existsByUserId(userId)) {
            throw new KocProfileAlreadyExistsException();
        }
        KocProfile profile = KocProfile.create(
                userId,
                command.fullName(), command.bio(), command.category(),
                command.location(), command.baseRate(), command.demographics(),
                command.avatarUrl(), clock.instant());
        // Race (2 request create đồng thời): adapter dịch DataIntegrityViolation -> KOC_003.
        KocProfile saved = repository.save(profile);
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
    }
}
