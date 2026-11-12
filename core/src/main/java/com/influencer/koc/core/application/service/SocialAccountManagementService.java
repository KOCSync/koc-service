package com.influencer.koc.core.application.service;

import com.influencer.koc.core.application.port.in.ManageSocialAccountUseCase;
import com.influencer.koc.core.application.port.out.KocAuditLogPort;
import com.influencer.koc.core.application.port.out.PendingFinalVerifyPort;
import com.influencer.koc.core.application.port.out.SocialAccountRepositoryPort;
import com.influencer.koc.core.application.port.out.SocialPlatformRepositoryPort;
import com.influencer.koc.core.domain.exception.OperationNotPermittedException;
import com.influencer.koc.core.domain.exception.SocialAccountNotFoundException;
import com.influencer.koc.core.domain.model.KocAuditEventType;
import com.influencer.koc.core.domain.model.KocAuditLog;
import com.influencer.koc.core.domain.model.PlatformType;
import com.influencer.koc.core.domain.model.SocialAccount;

import java.time.Clock;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** CRUD tài khoản MXH — ownership check giống service cũ (ADMIN bypass). R9: gate
 * chặn unlink TikTok khi có post TikTok chưa final-verify. Mọi thay đổi được ghi
 * append-only vào koc_audit_log. */
public class SocialAccountManagementService implements ManageSocialAccountUseCase {

    private final SocialAccountRepositoryPort repository;
    private final PendingFinalVerifyPort pendingFinalVerify;
    private final KocAuditLogPort auditLog;
    private final Clock clock;
    private final SocialPlatformRepositoryPort platforms;

    public SocialAccountManagementService(SocialAccountRepositoryPort repository,
                                          PendingFinalVerifyPort pendingFinalVerify,
                                          KocAuditLogPort auditLog,
                                          Clock clock) {
        this(repository, pendingFinalVerify, auditLog, clock, null);
    }

    public SocialAccountManagementService(SocialAccountRepositoryPort repository,
                                          PendingFinalVerifyPort pendingFinalVerify,
                                          KocAuditLogPort auditLog,
                                          Clock clock,
                                          SocialPlatformRepositoryPort platforms) {
        this.repository = Objects.requireNonNull(repository, "repository");
        this.pendingFinalVerify = Objects.requireNonNull(pendingFinalVerify, "pendingFinalVerify");
        this.auditLog = Objects.requireNonNull(auditLog, "auditLog");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.platforms = platforms;
    }

    @Override
    public SocialAccount create(UUID kocId, CreateCommand command) {
        requireEnabled(command.platform());
        SocialAccount account = SocialAccount.create(
                kocId, command.platform(), command.handle(), clock.instant());
        SocialAccount saved = repository.save(account);
        auditLog.append(KocAuditLog.append(kocId,
                KocAuditLog.ENTITY_SOCIAL_ACCOUNT, saved.getId(),
                KocAuditEventType.SOCIAL_ACCOUNT_CREATED, null, saved.getSource().name(), kocId,
                KocAuditLog.json("platform", saved.getPlatform(), "handle", saved.getHandle()),
                clock.instant()));
        return saved;
    }

    @Override
    public SocialAccount update(UUID id, UUID kocId, UpdateCommand command, boolean isAdmin) {
        SocialAccount account = findOwned(id, kocId, isAdmin);
        account.applyPatch(command.handle(), clock.instant());
        SocialAccount saved = repository.save(account);
        auditLog.append(KocAuditLog.append(account.getKocId(),
                KocAuditLog.ENTITY_SOCIAL_ACCOUNT, saved.getId(),
                KocAuditEventType.SOCIAL_ACCOUNT_UPDATED, null, null, kocId,
                KocAuditLog.json("platform", saved.getPlatform(), "handle", saved.getHandle(),
                        "admin", isAdmin),
                clock.instant()));
        return saved;
    }

    @Override
    public void delete(UUID id, UUID kocId, boolean isAdmin) {
        SocialAccount account = findOwned(id, kocId, isAdmin);
        // R9: KOC không được xoá tài khoản TikTok nếu còn post chưa final-verify.
        if (verificationSupported(account.getPlatform()) && !isAdmin) {
            if (pendingFinalVerify.hasPending(account.getKocId())) {
                auditLog.append(KocAuditLog.append(account.getKocId(),
                        KocAuditLog.ENTITY_SOCIAL_ACCOUNT, account.getId(),
                        KocAuditEventType.SOCIAL_UNLINK_BLOCKED, null, null, kocId,
                        KocAuditLog.json("reason", "R9_PENDING_FINAL_VERIFY",
                                "platform", account.getPlatform()),
                        clock.instant()));
                throw new OperationNotPermittedException(
                        "R9: Bạn có bài đang chờ final-verify — không thể huỷ liên kết TikTok. "
                                + "Vui lòng đợi doanh nghiệp hoàn tất kiểm tra hoặc liên hệ ADMIN.");
            }
        }
        repository.deleteById(id);
        auditLog.append(KocAuditLog.append(account.getKocId(),
                KocAuditLog.ENTITY_SOCIAL_ACCOUNT, account.getId(),
                KocAuditEventType.SOCIAL_ACCOUNT_DELETED,
                account.getSource().name(), null, kocId,
                KocAuditLog.json("platform", account.getPlatform(), "handle", account.getHandle(),
                        "admin", isAdmin),
                clock.instant()));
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
        SocialAccount saved = repository.save(account);
        auditLog.append(KocAuditLog.append(saved.getKocId(),
                KocAuditLog.ENTITY_SOCIAL_ACCOUNT, saved.getId(),
                KocAuditEventType.SOCIAL_ACCOUNT_VERIFIED, null, "VERIFIED", null,
                KocAuditLog.json("platform", saved.getPlatform(), "handle", saved.getHandle(),
                        "actor", "ADMIN"),
                clock.instant()));
        return saved;
    }

    private SocialAccount findOwned(UUID id, UUID kocId, boolean isAdmin) {
        SocialAccount account = repository.findById(id)
                .orElseThrow(() -> new SocialAccountNotFoundException(id));
        if (!isAdmin && !account.getKocId().equals(kocId)) {
            throw new OperationNotPermittedException("Chỉ chủ tài khoản mới được thao tác");
        }
        return account;
    }

    private void requireEnabled(PlatformType code) {
        if (platforms != null && !platforms.findByCode(code).map(p -> p.isEnabled()).orElse(false)) {
            throw new OperationNotPermittedException("Platform đang bị tắt: " + code);
        }
    }

    private boolean verificationSupported(PlatformType code) {
        return platforms == null ? code == PlatformType.TIKTOK
                : platforms.findByCode(code).map(p -> p.isVerificationSupported()).orElse(false);
    }
}
