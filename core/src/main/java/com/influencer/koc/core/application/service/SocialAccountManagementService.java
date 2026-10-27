package com.influencer.koc.core.application.service;

import com.influencer.koc.core.application.port.in.ManageSocialAccountUseCase;
import com.influencer.koc.core.application.port.out.PendingFinalVerifyPort;
import com.influencer.koc.core.application.port.out.SocialAccountRepositoryPort;
import com.influencer.koc.core.domain.exception.OperationNotPermittedException;
import com.influencer.koc.core.domain.exception.SocialAccountNotFoundException;
import com.influencer.koc.core.domain.model.PlatformType;
import com.influencer.koc.core.domain.model.SocialAccount;

import java.time.Clock;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** CRUD tài khoản MXH — ownership check giống service cũ (ADMIN bypass). R9: gate
 * chặn unlink TikTok khi có post TikTok chưa final-verify. */
public class SocialAccountManagementService implements ManageSocialAccountUseCase {

    private final SocialAccountRepositoryPort repository;
    private final PendingFinalVerifyPort pendingFinalVerify;
    private final Clock clock;

    public SocialAccountManagementService(SocialAccountRepositoryPort repository,
                                          PendingFinalVerifyPort pendingFinalVerify,
                                          Clock clock) {
        this.repository = Objects.requireNonNull(repository, "repository");
        this.pendingFinalVerify = Objects.requireNonNull(pendingFinalVerify, "pendingFinalVerify");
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
        SocialAccount account = findOwned(id, kocId, isAdmin);
        // R9: KOC không được xoá tài khoản TikTok nếu còn post chưa final-verify.
        if (account.getPlatform() == PlatformType.TIKTOK && !isAdmin) {
            if (pendingFinalVerify.hasPending(account.getKocId())) {
                throw new OperationNotPermittedException(
                        "R9: Bạn có bài đang chờ final-verify — không thể huỷ liên kết TikTok. "
                                + "Vui lòng đợi doanh nghiệp hoàn tất kiểm tra hoặc liên hệ ADMIN.");
            }
        }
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
