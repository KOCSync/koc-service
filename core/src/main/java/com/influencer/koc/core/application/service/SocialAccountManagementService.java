package com.influencer.koc.core.application.service;

import com.influencer.koc.core.application.port.in.ManageSocialAccountUseCase;
import com.influencer.koc.core.application.port.out.SocialAccountRepositoryPort;
import com.influencer.koc.core.domain.exception.OperationNotPermittedException;
import com.influencer.koc.core.domain.exception.SocialAccountNotFoundException;
import com.influencer.koc.core.domain.model.SocialAccount;

import java.time.Clock;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** CRUD tài khoản MXH — ownership check giống service cũ (ADMIN bypass). */
public class SocialAccountManagementService implements ManageSocialAccountUseCase {

    private final SocialAccountRepositoryPort repository;
    private final Clock clock;

    public SocialAccountManagementService(SocialAccountRepositoryPort repository, Clock clock) {
        this.repository = Objects.requireNonNull(repository, "repository");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    @Override
    public SocialAccount create(UUID kocId, CreateCommand command) {
        SocialAccount account = SocialAccount.create(
                kocId, command.platform(), command.handle(), clock.instant());
        return repository.save(account);
    }

    @Override
    public SocialAccount update(UUID id, UUID kocId, UpdateCommand command, boolean isAdmin) {
        SocialAccount account = findOwned(id, kocId, isAdmin);
        account.applyPatch(command.handle(), clock.instant());
        return repository.save(account);
    }

    @Override
    public void delete(UUID id, UUID kocId, boolean isAdmin) {
        findOwned(id, kocId, isAdmin);
        repository.deleteById(id);
    }

    @Override
    public List<SocialAccount> getMine(UUID kocId) {
        return repository.findByKocId(kocId);
    }

    @Override
    public SocialAccount verify(UUID id) {
        SocialAccount account = repository.findById(id)
                .orElseThrow(() -> new SocialAccountNotFoundException(id));
        account.markVerified(clock.instant());
        return repository.save(account);
    }

    private SocialAccount findOwned(UUID id, UUID kocId, boolean isAdmin) {
        SocialAccount account = repository.findById(id)
                .orElseThrow(() -> new SocialAccountNotFoundException(id));
        if (!isAdmin && !account.getKocId().equals(kocId)) {
            throw new OperationNotPermittedException("Chỉ chủ tài khoản mới được thao tác");
        }
        return account;
    }
}
