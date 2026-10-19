package com.influencer.koc.core.application.service;

import com.influencer.koc.core.application.port.in.SocialOAuthUseCase;
import com.influencer.koc.core.application.port.out.OAuthStateStorePort;
import com.influencer.koc.core.application.port.out.SocialAccountRepositoryPort;
import com.influencer.koc.core.application.port.out.TikTokApiPort;
import com.influencer.koc.core.application.port.out.TokenCipherPort;
import com.influencer.koc.core.domain.exception.BadRequestException;
import com.influencer.koc.core.domain.exception.OperationNotPermittedException;
import com.influencer.koc.core.domain.exception.SocialAccountNotFoundException;
import com.influencer.koc.core.domain.model.SocialAccount;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.Objects;
import java.util.UUID;

/**
 * Luồng OAuth TikTok (PKCE) — xác minh follower/engagement thật từ API (fix A1).
 *
 * <p>Flow: getAuthorizeUrl (sinh state + PKCE pair) → KOC login TikTok → callback →
 * handleCallback (exchange code + code_verifier → fetch user info → tính engagement →
 * applyOAuthData). Token OAuth được MÃ HÓA (AES) trước khi lưu — phục vụ re-verify
 * định kỳ chống follow ảo (fix A4).</p>
 */
public class SocialOAuthService implements SocialOAuthUseCase {

    private final SocialAccountRepositoryPort accounts;
    private final OAuthStateStorePort stateStore;
    private final TikTokApiPort tikTokApi;
    private final TokenCipherPort tokenCipher;
    private final Clock clock;

    private final SecureRandom secureRandom = new SecureRandom();

    public SocialOAuthService(SocialAccountRepositoryPort accounts,
                              OAuthStateStorePort stateStore,
                              TikTokApiPort tikTokApi,
                              TokenCipherPort tokenCipher,
                              Clock clock) {
        this.accounts = Objects.requireNonNull(accounts, "accounts");
        this.stateStore = Objects.requireNonNull(stateStore, "stateStore");
        this.tikTokApi = Objects.requireNonNull(tikTokApi, "tikTokApi");
        this.tokenCipher = Objects.requireNonNull(tokenCipher, "tokenCipher");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    @Override
    public String getAuthorizeUrl(UUID kocId, UUID socialAccountId) {
        SocialAccount account = accounts.findById(socialAccountId)
                .orElseThrow(() -> new SocialAccountNotFoundException(socialAccountId));
        if (!account.getKocId().equals(kocId)) {
            throw new OperationNotPermittedException("Bạn không sở hữu tài khoản MXH này");
        }

        String state = UUID.randomUUID().toString();
        String codeVerifier = generateCodeVerifier();
        String codeChallenge = generateCodeChallenge(codeVerifier);
        stateStore.save(state, kocId, socialAccountId, codeVerifier);
        return tikTokApi.buildAuthUrl(state, codeChallenge);
    }

    @Override
    public SocialAccount handleCallback(String code, String state) {
        if (code == null || code.isBlank()) {
            throw new BadRequestException("Thiếu authorization code từ TikTok");
        }
        OAuthStateStorePort.OAuthState oauthState = stateStore.consume(state);
        if (oauthState == null) {
            throw new BadRequestException("State không hợp lệ hoặc đã hết hạn");
        }

        TikTokApiPort.TikTokToken token = tikTokApi.exchangeCode(code, oauthState.codeVerifier());
        TikTokApiPort.TikTokUserInfo userInfo = tikTokApi.fetchUserInfo(token.accessToken());

        SocialAccount account = accounts.findById(oauthState.socialAccountId())
                .orElseThrow(() -> new SocialAccountNotFoundException(oauthState.socialAccountId()));

        // Ghi số liệu OAuth — source = OAUTH_TIKTOK, verifiedAt = now (fix A1).
        account.applyOAuthData(
                userInfo.displayName(),
                userInfo.followerCount(),
                userInfo.engagementRate(),
                clock.instant());

        // Lưu token MÃ HÓA để scheduler re-verify định kỳ (fix A4).
        Instant now = clock.instant();
        account.storeOAuthTokens(
                tokenCipher.encrypt(token.accessToken()),
                token.refreshToken() == null ? null : tokenCipher.encrypt(token.refreshToken()),
                token.expiresInSeconds() == null ? null : now.plusSeconds(token.expiresInSeconds()),
                now);
        return accounts.save(account);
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
