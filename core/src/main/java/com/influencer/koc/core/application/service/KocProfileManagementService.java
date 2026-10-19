package com.influencer.koc.core.application.service;

import com.influencer.koc.core.application.port.in.ManageKocProfileUseCase;
import com.influencer.koc.core.application.port.out.KocProfileRepositoryPort;
import com.influencer.koc.core.domain.exception.KocProfileAlreadyExistsException;
import com.influencer.koc.core.domain.exception.KocProfileNotFoundException;
import com.influencer.koc.core.domain.model.KocProfile;

import java.time.Clock;
import java.util.Objects;
import java.util.UUID;

/** CRUD hồ sơ KOC — logic khớp service cũ (exists check + race catch ở adapter). */
public class KocProfileManagementService implements ManageKocProfileUseCase {

    private final KocProfileRepositoryPort repository;
    private final Clock clock;

    public KocProfileManagementService(KocProfileRepositoryPort repository, Clock clock) {
        this.repository = Objects.requireNonNull(repository, "repository");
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
        return repository.save(profile);
    }

    @Override
    public KocProfile updateMine(UUID userId, UpdateCommand command) {
        KocProfile profile = repository.findByUserId(userId)
                .orElseThrow(() -> new KocProfileNotFoundException("Chưa có hồ sơ KOC — tạo trước khi dùng"));
        profile.applyPatch(
                command.fullName(), command.bio(), command.category(),
                command.location(), command.baseRate(), command.demographics(),
                command.avatarUrl(), clock.instant());
        return repository.save(profile);
    }

    @Override
    public void delete(UUID id) {
        if (!repository.existsById(id)) {
            throw new KocProfileNotFoundException("KocProfile not found with id: '" + id + "'");
        }
        repository.deleteById(id);
    }
}
