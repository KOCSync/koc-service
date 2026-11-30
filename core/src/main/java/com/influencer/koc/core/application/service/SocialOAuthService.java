package com.influencer.koc.core.application.service;

import com.influencer.koc.core.application.port.in.SocialOAuthUseCase;
import com.influencer.koc.core.application.port.out.KocAuditLogPort;
import com.influencer.koc.core.application.port.out.OAuthStateStorePort;
import com.influencer.koc.core.application.port.out.PlatformApiPort;
import com.influencer.koc.core.application.port.out.SocialAccountRepositoryPort;
import com.influencer.koc.core.application.port.out.SocialPlatformRepositoryPort;
import com.influencer.koc.core.application.port.out.TokenCipherPort;
import com.influencer.koc.core.domain.exception.BadRequestException;
import com.influencer.koc.core.domain.exception.OperationNotPermittedException;
import com.influencer.koc.core.domain.exception.SocialAccountNotFoundException;
import com.influencer.koc.core.domain.model.KocAuditEventType;
import com.influencer.koc.core.domain.model.KocAuditLog;
import com.influencer.koc.core.domain.model.PlatformType;
import com.influencer.koc.core.domain.model.SocialAccount;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Luồng OAuth multi-platform (TikTok PKCE / Facebook + Instagram Graph) —
 * xác minh follower/engagement thật từ API (fix A1). Dispatch đúng adapter
 * qua Map&lt;PlatformType, PlatformApiPort&gt; theo platform của social account.
 *
 * <p>Flow: getAuthorizeUrl (sinh state + PKCE pair) → KOC login → callback →
 * handleCallback (exchange code + code_verifier → fetch user info → tính engagement →
 * applyOAuthData). Token OAuth được MÃ HÓA (AES) trước khi lưu — phục vụ re-verify
 * định kỳ chống follow ảo (fix A4).</p>
 */
public class SocialOAuthService implements SocialOAuthUseCase {

    private final SocialAccountRepositoryPort accounts;
    private final OAuthStateStorePort stateStore;
    private final Map<PlatformType, PlatformApiPort> platformApis;
    private final TokenCipherPort tokenCipher;
    private final KocAuditLogPort auditLog;
    private final Clock clock;
    private final SocialPlatformRepositoryPort platforms;

    private final SecureRandom secureRandom = new SecureRandom();

    public SocialOAuthService(SocialAccountRepositoryPort accounts,
                              OAuthStateStorePort stateStore,
                              Map<PlatformType, PlatformApiPort> platformApis,
                              TokenCipherPort tokenCipher,
                              KocAuditLogPort auditLog,
                              Clock clock) {
        this(accounts, stateStore, platformApis, tokenCipher, auditLog, clock, null);
    }

    public SocialOAuthService(SocialAccountRepositoryPort accounts,
                              OAuthStateStorePort stateStore,
                              Map<PlatformType, PlatformApiPort> platformApis,
                              TokenCipherPort tokenCipher,
                              KocAuditLogPort auditLog,
                              Clock clock,
                              SocialPlatformRepositoryPort platforms) {
        this.accounts = Objects.requireNonNull(accounts, "accounts");
        this.stateStore = Objects.requireNonNull(stateStore, "stateStore");
        this.platformApis = Objects.requireNonNull(platformApis, "platformApis");
        this.tokenCipher = Objects.requireNonNull(tokenCipher, "tokenCipher");
        this.auditLog = Objects.requireNonNull(auditLog, "auditLog");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.platforms = platforms;
    }

    @Override
    public String getAuthorizeUrl(UUID kocId, UUID socialAccountId) {
        return authorizeUrl(kocId, socialAccountId, false);
    }

    @Override
    public String getPostingAuthorizeUrl(UUID kocId, UUID socialAccountId) {
        return authorizeUrl(kocId, socialAccountId, true);
    }

    private String authorizeUrl(UUID kocId, UUID socialAccountId, boolean posting) {
        SocialAccount account = accounts.findById(socialAccountId)
                .orElseThrow(() -> new SocialAccountNotFoundException(socialAccountId));
        if (!account.getKocId().equals(kocId)) {
            throw new OperationNotPermittedException("Bạn không sở hữu tài khoản MXH này");
        }
        if (posting && account.getPlatform() != PlatformType.TIKTOK) {
            throw new BadRequestException("Chỉ hỗ trợ đăng TikTok trực tiếp cho tài khoản TikTok");
        }
        requireEnabled(account.getPlatform());
        PlatformApiPort api = platformApis.get(account.getPlatform());
        if (api == null) {
            throw new BadRequestException(
                    "Chưa hỗ trợ OAuth cho platform: " + account.getPlatform());
        }

        String state = UUID.randomUUID().toString();
        String codeVerifier = generateCodeVerifier();
        String codeChallenge = generateCodeChallenge(codeVerifier);
        stateStore.save(state, kocId, socialAccountId, codeVerifier);
        return posting ? api.buildPostingAuthUrl(state, codeChallenge) : api.buildAuthUrl(state, codeChallenge);
    }

    @Override
    public SocialAccount handleCallback(String code, String state) {
        if (code == null || code.isBlank()) {
            throw new BadRequestException("Thiếu authorization code từ platform");
        }
        OAuthStateStorePort.OAuthState oauthState = stateStore.consume(state);
        if (oauthState == null) {
            throw new BadRequestException("State không hợp lệ hoặc đã hết hạn");
        }

        SocialAccount account = accounts.findById(oauthState.socialAccountId())
                .orElseThrow(() -> new SocialAccountNotFoundException(oauthState.socialAccountId()));
        if (!account.getKocId().equals(oauthState.kocId())) {
            throw new OperationNotPermittedException("Tài khoản không thuộc KOC trong state");
        }
        PlatformApiPort api = platformApis.get(account.getPlatform());
        if (api == null) {
            throw new BadRequestException(
                    "Chưa hỗ trợ OAuth cho platform: " + account.getPlatform());
        }

        PlatformApiPort.PlatformToken token;
        PlatformApiPort.PlatformUserInfo userInfo;
        try {
            token = api.exchangeCode(code, oauthState.codeVerifier());
            // Facebook: doi short-lived sang long-lived (~60 ngay) truoc khi fetch
            // Page token can user token dai han de khong het han (A4 re-verify).
            if (account.getPlatform() == PlatformType.FACEBOOK) {
                token = api.exchangeForLongLivedToken(token.accessToken());
            }
            userInfo = api.fetchUserInfo(token.accessToken());
            if (account.getPlatform() == PlatformType.TIKTOK
                    && (token.openId() == null || token.openId().isBlank()
                    || !token.openId().equals(userInfo.openId())
                    || (account.getOpenId() != null && !account.getOpenId().equals(token.openId())))) {
                throw new IllegalStateException("TikTok account identity mismatch");
            }
        } catch (RuntimeException e) {
            // Lỗi gọi platform API — ghi audit rồi ném lại để API layer dịch response.
            auditLog.append(KocAuditLog.append(account.getKocId(),
                    KocAuditLog.ENTITY_SOCIAL_ACCOUNT, account.getId(),
                    KocAuditEventType.ERROR, null, "FAILED", oauthState.kocId(),
                    KocAuditLog.json("reason", "OAUTH_EXCHANGE_FAILED",
                            "platform", account.getPlatform()),
                    clock.instant()));
            throw e;
        }

        // Ghi số liệu OAuth — source theo platform (OAUTH_TIKTOK/OAUTH_FACEBOOK/
        // OAUTH_INSTAGRAM), verifiedAt = now (fix A1).
        account.applyOAuthData(
                SocialAccount.Source.oauthSourceFor(account.getPlatform()),
                userInfo.displayName(),
                userInfo.followerCount(),
                userInfo.engagementRate(),
                clock.instant());
        if (account.getPlatform() == PlatformType.TIKTOK) {
            account.setPlatformIdentity(token.openId(), userInfo.unionId(),
                    userInfo.avatarUrl(), userInfo.displayName());
            account.setPlatformStats(userInfo.followingCount(), userInfo.likesCount(), userInfo.videoCount(), clock.instant());
            account.setNeedsReauth(false);
        }

        // Lưu token MÃ HÓA để scheduler re-verify định kỳ (fix A4).
        Instant now = clock.instant();
        account.storeOAuthTokens(
                tokenCipher.encrypt(token.accessToken()),
                token.refreshToken() == null ? null : tokenCipher.encrypt(token.refreshToken()),
                token.expiresInSeconds() == null ? null : now.plusSeconds(token.expiresInSeconds()),
                now);
        SocialAccount saved = accounts.save(account);
        auditLog.append(KocAuditLog.append(account.getKocId(),
                KocAuditLog.ENTITY_SOCIAL_ACCOUNT, account.getId(),
                KocAuditEventType.OAUTH_COMPLETED,
                null, SocialAccount.Source.oauthSourceFor(account.getPlatform()).name(),
                oauthState.kocId(),
                KocAuditLog.json("platform", account.getPlatform(), "handle", userInfo.displayName(),
                        "followersCount", userInfo.followerCount()),
                now));
        return saved;
    }

    private void requireEnabled(PlatformType code) {
        if (platforms != null && !platforms.findByCode(code).map(p -> p.isEnabled()).orElse(false)) {
            throw new OperationNotPermittedException("Platform đang bị tắt: " + code);
        }
    }

    /** PKCE code_verifier: 64 ký tự base64url (RFC 7636 cho phép 43–128). */
    private String generateCodeVerifier() {
        byte[] bytes = new byte[48];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /**
     * PKCE code_challenge = HEX(SHA-256(code_verifier)) — TikTok Desktop dùng hex encoding,
     * KHÔNG phải base64url chuẩn RFC 7636 (docs TikTok Login Kit Desktop).
     */
    private String generateCodeChallenge(String codeVerifier) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(codeVerifier.getBytes(StandardCharsets.US_ASCII));
            return java.util.HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 không khả dụng", e);
        }
    }
}
