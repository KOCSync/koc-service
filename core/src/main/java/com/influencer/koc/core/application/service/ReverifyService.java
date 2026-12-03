package com.influencer.koc.core.application.service;

import com.influencer.koc.core.application.port.in.ReverifyUseCase;
import com.influencer.koc.core.application.port.out.KocAuditLogPort;
import com.influencer.koc.core.application.port.out.KycGatewayPort;
import com.influencer.koc.core.application.port.out.PlatformApiPort;
import com.influencer.koc.core.application.port.out.SocialAccountRepositoryPort;
import com.influencer.koc.core.application.port.out.SocialPlatformRepositoryPort;
import com.influencer.koc.core.application.port.out.TokenCipherPort;
import com.influencer.koc.core.domain.exception.BadRequestException;
import com.influencer.koc.core.domain.exception.SocialAccountNotFoundException;
import com.influencer.koc.core.domain.model.KocAuditEventType;
import com.influencer.koc.core.domain.model.KocAuditLog;
import com.influencer.koc.core.domain.model.PlatformType;
import com.influencer.koc.core.domain.model.SocialAccount;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Re-verify định kỳ (fix A4 chống follow ảo):
 * đọc token MÃ HÓA từ DB → access token hết hạn thì refresh → fetch số liệu
 * mới từ API platform (dispatch theo {@link SocialAccount#getPlatform()}) →
 * ghi lại qua applyOAuthData (source = OAUTH_TIKTOK/OAUTH_FACEBOOK/OAUTH_INSTAGRAM).
 *
 * <p>Lỗi 1 account không chặn các account còn lại (reverifyAll thu thập errors).</p>
 */
public class ReverifyService implements ReverifyUseCase {

    private final SocialAccountRepositoryPort accounts;
    private final Map<PlatformType, PlatformApiPort> platformApis;
    private final TokenCipherPort tokenCipher;
    private final KocAuditLogPort auditLog;
    private final Clock clock;
    private final SocialPlatformRepositoryPort platforms;
    private final KycGatewayPort kycGateway;

    public ReverifyService(SocialAccountRepositoryPort accounts,
                           Map<PlatformType, PlatformApiPort> platformApis,
                           TokenCipherPort tokenCipher,
                           KocAuditLogPort auditLog,
                           Clock clock,
                           SocialPlatformRepositoryPort platforms,
                           KycGatewayPort kycGateway) {
        this.accounts = Objects.requireNonNull(accounts, "accounts");
        this.platformApis = Objects.requireNonNull(platformApis, "platformApis");
        this.tokenCipher = Objects.requireNonNull(tokenCipher, "tokenCipher");
        this.auditLog = Objects.requireNonNull(auditLog, "auditLog");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.platforms = platforms;
        this.kycGateway = Objects.requireNonNull(kycGateway, "kycGateway");
    }

    @Override
    public SocialAccount reverify(UUID socialAccountId) {
        SocialAccount account = accounts.findById(socialAccountId)
                .orElseThrow(() -> new SocialAccountNotFoundException(socialAccountId));
        KycFacadeService.requireApproved(kycGateway, account.getKocId());
        if (platforms != null && !platforms.findByCode(account.getPlatform()).map(p -> p.isEnabled()).orElse(false)) {
            throw new BadRequestException("Platform đang bị tắt: " + account.getPlatform());
        }

        if (account.getOauthTokenEncrypted() == null) {
            throw new BadRequestException("Tài khoản chưa lưu token OAuth — cần Connect "
                    + account.getPlatform() + " lại trước khi re-verify");
        }
        PlatformApiPort api = platformApis.get(account.getPlatform());
        if (api == null) {
            throw new BadRequestException(
                    "Chưa hỗ trợ re-verify cho platform: " + account.getPlatform());
        }

        Instant now = clock.instant();
        String attemptedRefreshEncrypted = account.getOauthRefreshEncrypted();
        String accessToken = tokenCipher.decrypt(account.getOauthTokenEncrypted());
        Instant expiresAt = account.getOauthTokenExpiresAt();

        boolean expired = expiresAt == null || !expiresAt.isAfter(now);
        if (expired) {
            if (account.getOauthRefreshEncrypted() == null) {
                if (account.getPlatform() == PlatformType.TIKTOK || account.getPlatform() == PlatformType.YOUTUBE) {
                    accounts.markNeedsReauthIfRefreshMatches(account.getId(), null);
                    throw new com.influencer.koc.core.domain.exception.SocialReauthorizationException(account.getPlatform().name());
                }
                throw new BadRequestException("Token OAuth đã hết hạn và không có refresh token — cần Connect "
                        + account.getPlatform() + " lại");
            }
            PlatformApiPort.PlatformToken refreshed;
            try {
                refreshed = api.refreshAccessToken(tokenCipher.decrypt(account.getOauthRefreshEncrypted()));
            } catch (com.influencer.koc.core.domain.exception.SocialReauthorizationException e) {
                accounts.markNeedsReauthIfRefreshMatches(account.getId(), account.getOauthRefreshEncrypted());
                throw e;
            }
            account.storeOAuthTokens(
                    tokenCipher.encrypt(refreshed.accessToken()),
                    refreshed.refreshToken() == null ? null : tokenCipher.encrypt(refreshed.refreshToken()),
                    refreshed.expiresInSeconds() == null ? null : now.plusSeconds(refreshed.expiresInSeconds()),
                    now);
            accessToken = refreshed.accessToken();
            account.storeGrantedScopes(refreshed.scopes());
        }

        PlatformApiPort.PlatformUserInfo userInfo;
        try {
            userInfo = api.fetchUserInfo(accessToken);
            if ((account.getPlatform() == PlatformType.TIKTOK || account.getPlatform() == PlatformType.YOUTUBE)
                    && account.getOpenId() != null
                    && !account.getOpenId().equals(userInfo.openId())) {
                throw new IllegalStateException("Social account identity mismatch");
            }
        } catch (com.influencer.koc.core.domain.exception.SocialReauthorizationException e) {
            accounts.markNeedsReauthIfRefreshMatches(account.getId(), attemptedRefreshEncrypted);
            throw e;
        } catch (RuntimeException e) {
            auditLog.append(KocAuditLog.append(account.getKocId(),
                    KocAuditLog.ENTITY_SOCIAL_ACCOUNT, account.getId(),
                    KocAuditEventType.ERROR, account.getSource().name(), "FAILED", null,
                    KocAuditLog.json("reason", "REVERIFY_FAILED", "platform", account.getPlatform()),
                    clock.instant()));
            throw e;
        }
        account.applyOAuthData(
                SocialAccount.Source.oauthSourceFor(account.getPlatform()),
                account.getPlatform() == PlatformType.YOUTUBE ? userInfo.openId() : userInfo.displayName(),
                userInfo.followerCount(),
                userInfo.engagementRate(),
                clock.instant());
        if (account.getPlatform() == PlatformType.TIKTOK) {
            account.setPlatformStats(userInfo.followingCount(), userInfo.likesCount(), userInfo.videoCount(), clock.instant());
        }
        if (account.getPlatform() == PlatformType.YOUTUBE) {
            account.setPlatformIdentity(userInfo.openId(), null, userInfo.avatarUrl(), userInfo.displayName());
            account.setPlatformStats(null, null, userInfo.videoCount(), clock.instant());
        }
        SocialAccount saved = accounts.save(account);
        auditLog.append(KocAuditLog.append(account.getKocId(),
                KocAuditLog.ENTITY_SOCIAL_ACCOUNT, account.getId(),
                KocAuditEventType.OAUTH_REVERIFIED,
                null, SocialAccount.Source.oauthSourceFor(account.getPlatform()).name(), null,
                KocAuditLog.json("platform", account.getPlatform(), "handle", userInfo.displayName(),
                        "followersCount", userInfo.followerCount()),
                clock.instant()));
        return saved;
    }

    @Override
    public ReverifyResult reverifyAll() {
        List<SocialAccount> targets = accounts.findReverifyTargets();
        int updated = 0;
        List<String> errors = new ArrayList<>();
        for (SocialAccount target : targets) {
            if (target.isNeedsReauth()) continue;
            try {
                reverify(target.getId());
                updated++;
            } catch (Exception e) {
                // reverify() đã tự ghi ERROR vào koc_audit_log — chỉ thu thập messages.
                errors.add(target.getId() + ": " + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()));
            }
        }
        return new ReverifyResult(targets.size(), updated, errors);
    }
}
