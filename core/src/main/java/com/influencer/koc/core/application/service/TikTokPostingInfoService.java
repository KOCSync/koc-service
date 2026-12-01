package com.influencer.koc.core.application.service;

import com.influencer.koc.core.application.port.in.GetTikTokPostingInfo;
import com.influencer.koc.core.application.port.out.PlatformApiPort;
import com.influencer.koc.core.application.port.out.SocialAccountRepositoryPort;
import com.influencer.koc.core.application.port.out.TikTokPostingPort;
import com.influencer.koc.core.application.port.out.TokenCipherPort;
import com.influencer.koc.core.domain.exception.BadRequestException;
import com.influencer.koc.core.domain.exception.OperationNotPermittedException;
import com.influencer.koc.core.domain.exception.SocialAccountNotFoundException;
import com.influencer.koc.core.domain.exception.SocialReauthorizationException;
import com.influencer.koc.core.domain.model.PlatformType;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

public class TikTokPostingInfoService implements GetTikTokPostingInfo {
    private final SocialAccountRepositoryPort accounts;
    private final PlatformApiPort api;
    private final TikTokPostingPort posting;
    private final TokenCipherPort cipher;
    private final Clock clock;

    public TikTokPostingInfoService(SocialAccountRepositoryPort accounts, PlatformApiPort api,
                                    TikTokPostingPort posting, TokenCipherPort cipher, Clock clock) {
        this.accounts = accounts;
        this.api = api;
        this.posting = posting;
        this.cipher = cipher;
        this.clock = clock;
    }

    @Override
    public TikTokPostingPort.CreatorInfo getCreatorInfo(UUID kocId, UUID accountId) {
        return posting.getCreatorInfo(accessToken(kocId, accountId));
    }

    @Override
    public TikTokPostingPort.PostingStatus getStatus(UUID kocId, UUID accountId, String publishId) {
        if (publishId == null || publishId.isBlank() || publishId.length() > 64) {
            throw new BadRequestException("Mã đăng TikTok không hợp lệ");
        }
        return posting.getStatus(accessToken(kocId, accountId), publishId);
    }

    @Override
    public String initDirectPost(UUID kocId, UUID accountId, TikTokPostingPort.DirectPostRequest request) {
        if (request == null) throw new BadRequestException("Thiếu thông tin bài đăng TikTok");
        // Resolve credentials before entering the non-idempotent provider call.
        String token = accessToken(kocId, accountId);
        return posting.initDirectPost(token, request);
    }

    private String accessToken(UUID kocId, UUID accountId) {
        var account = accounts.findById(accountId).orElseThrow(() -> new SocialAccountNotFoundException(accountId));
        if (!account.getKocId().equals(kocId)) throw new OperationNotPermittedException("Bạn không sở hữu tài khoản này");
        if (account.getPlatform() != PlatformType.TIKTOK || account.getOauthTokenEncrypted() == null) {
            throw new BadRequestException("Vui lòng liên kết tài khoản TikTok trước");
        }
        Instant now = clock.instant();
        String token = cipher.decrypt(account.getOauthTokenEncrypted());
        if (account.getOauthTokenExpiresAt() == null || !account.getOauthTokenExpiresAt().isAfter(now)) {
            String oldRefresh = account.getOauthRefreshEncrypted();
            if (oldRefresh == null) {
                accounts.markNeedsReauthIfRefreshMatches(accountId, null);
                throw new SocialReauthorizationException();
            }
            PlatformApiPort.PlatformToken refreshed;
            try {
                refreshed = api.refreshAccessToken(cipher.decrypt(oldRefresh));
            } catch (SocialReauthorizationException e) {
                accounts.markNeedsReauthIfRefreshMatches(accountId, oldRefresh);
                throw e;
            }
            if (account.getOpenId() != null && refreshed.openId() != null
                    && !account.getOpenId().equals(refreshed.openId())) {
                throw new IllegalStateException("TikTok account identity mismatch");
            }
            account.storeOAuthTokens(cipher.encrypt(refreshed.accessToken()),
                    refreshed.refreshToken() == null ? null : cipher.encrypt(refreshed.refreshToken()),
                    refreshed.expiresInSeconds() == null ? null : now.plusSeconds(refreshed.expiresInSeconds()), now);
            accounts.save(account);
            token = refreshed.accessToken();
        }
        return token;
    }
}
