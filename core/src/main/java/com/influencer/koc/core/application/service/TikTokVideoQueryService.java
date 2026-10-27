package com.influencer.koc.core.application.service;

import com.influencer.koc.core.application.port.in.GetTikTokVideoQuery;
import com.influencer.koc.core.application.port.out.SocialAccountRepositoryPort;
import com.influencer.koc.core.application.port.out.TikTokApiPort;
import com.influencer.koc.core.application.port.out.TokenCipherPort;
import com.influencer.koc.core.domain.exception.BadRequestException;
import com.influencer.koc.core.domain.exception.TikTokVerificationException;
import com.influencer.koc.core.domain.model.PlatformType;
import com.influencer.koc.core.domain.model.SocialAccount;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * BIZ-5 — tra cứu video TikTok cho final-verify:
 * đọc account TIKTOK có token MÃ HÓA → hết hạn thì refresh (giữ pattern của
 * {@link ReverifyService}) → gọi v2/video/list tìm videoId.
 *
 * <p>Chưa link OAuth / KOC unlink TikTok khi có bài chưa final-verify
 * → throw {@link TikTokVerificationException} (caller phải đánh FAIL,
 * không bỏ qua).</p>
 */
public class TikTokVideoQueryService implements GetTikTokVideoQuery {

    private final SocialAccountRepositoryPort accounts;
    private final TikTokApiPort tikTokApi;
    private final TokenCipherPort tokenCipher;
    private final Clock clock;

    public TikTokVideoQueryService(SocialAccountRepositoryPort accounts,
                                   TikTokApiPort tikTokApi,
                                   TokenCipherPort tokenCipher,
                                   Clock clock) {
        this.accounts = Objects.requireNonNull(accounts, "accounts");
        this.tikTokApi = Objects.requireNonNull(tikTokApi, "tikTokApi");
        this.tokenCipher = Objects.requireNonNull(tokenCipher, "tokenCipher");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    @Override
    public VideoInfo getVideo(UUID kocId, String videoId) {
        if (kocId == null || videoId == null || videoId.isBlank()) {
            throw new BadRequestException("kocId và videoId là bắt buộc");
        }
        String vid = videoId.trim();
        SocialAccount account = accounts.findByKocId(kocId).stream()
                .filter(a -> a.getPlatform() == PlatformType.TIKTOK)
                .findFirst()
                .orElse(null);
        if (account == null) {
            throw new TikTokVerificationException("NO_TIKTOK_ACCOUNT");
        }
        if (account.getOauthTokenEncrypted() == null) {
            throw new TikTokVerificationException("NO_TOKEN");
        }

        Instant now = clock.instant();
        String accessToken = tokenCipher.decrypt(account.getOauthTokenEncrypted());
        Instant expiresAt = account.getOauthTokenExpiresAt();
        boolean expired = expiresAt == null || !expiresAt.isAfter(now);
        if (expired) {
            if (account.getOauthRefreshEncrypted() == null) {
                throw new TikTokVerificationException("TOKEN_EXPIRED_NO_REFRESH");
            }
            TikTokApiPort.TikTokToken refreshed = tikTokApi.refreshAccessToken(
                    tokenCipher.decrypt(account.getOauthRefreshEncrypted()));
            account.storeOAuthTokens(
                    tokenCipher.encrypt(refreshed.accessToken()),
                    refreshed.refreshToken() == null ? null : tokenCipher.encrypt(refreshed.refreshToken()),
                    refreshed.expiresInSeconds() == null ? null : now.plusSeconds(refreshed.expiresInSeconds()),
                    now);
            accounts.save(account);
            accessToken = refreshed.accessToken();
        }

        TikTokApiPort.TikTokVideoInfo info = tikTokApi.fetchVideoInfo(accessToken, vid);
        return new VideoInfo(kocId, vid, true, info.exists(), info.title(),
                info.description(), info.hashtags(), null);
    }
}
