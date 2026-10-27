package com.influencer.koc.core.application.service;

import com.influencer.koc.core.application.port.in.GetSocialVideoQuery;
import com.influencer.koc.core.application.port.out.PlatformApiPort;
import com.influencer.koc.core.application.port.out.SocialAccountRepositoryPort;
import com.influencer.koc.core.application.port.out.TokenCipherPort;
import com.influencer.koc.core.domain.exception.BadRequestException;
import com.influencer.koc.core.domain.exception.SocialVerificationException;
import com.influencer.koc.core.domain.model.PlatformType;
import com.influencer.koc.core.domain.model.SocialAccount;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * BIZ-5 (multi-platform) — tra cứu bài đăng cho final-verify:
 * đọc account theo platform có token MÃ HÓA → hết hạn thì refresh (giữ pattern
 * {@link ReverifyService}) → gọi API platform (TikTok ban đầu / Meta Graph) tìm postId.
 *
 * <p>Chưa link OAuth / KOC unlink khi có bài chưa final-verify
 * → throw {@link SocialVerificationException} (caller phải đánh FAIL,
 * không bỏ qua).</p>
 */
public class SocialVideoQueryService implements GetSocialVideoQuery {

    private final SocialAccountRepositoryPort accounts;
    private final Map<PlatformType, PlatformApiPort> platformApis;
    private final TokenCipherPort tokenCipher;
    private final Clock clock;

    public SocialVideoQueryService(SocialAccountRepositoryPort accounts,
                                   Map<PlatformType, PlatformApiPort> platformApis,
                                   TokenCipherPort tokenCipher,
                                   Clock clock) {
        this.accounts = Objects.requireNonNull(accounts, "accounts");
        this.platformApis = Objects.requireNonNull(platformApis, "platformApis");
        this.tokenCipher = Objects.requireNonNull(tokenCipher, "tokenCipher");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    @Override
    public VideoInfo getVideo(UUID kocId, PlatformType platform, String videoId) {
        if (kocId == null || videoId == null || videoId.isBlank()) {
            throw new BadRequestException("kocId và videoId là bắt buộc");
        }
        if (platform == null || platformApis.get(platform) == null) {
            throw new BadRequestException("Không hỗ trợ platform video query: " + platform);
        }
        String vid = videoId.trim();
        PlatformApiPort api = platformApis.get(platform);
        SocialAccount account = accounts.findByKocId(kocId).stream()
                .filter(a -> a.getPlatform() == platform)
                .findFirst()
                .orElse(null);
        if (account == null) {
            throw new SocialVerificationException("NO_" + platform.name() + "_ACCOUNT");
        }
        if (account.getOauthTokenEncrypted() == null) {
            throw new SocialVerificationException("NO_TOKEN");
        }

        Instant now = clock.instant();
        String accessToken = tokenCipher.decrypt(account.getOauthTokenEncrypted());
        Instant expiresAt = account.getOauthTokenExpiresAt();
        boolean expired = expiresAt == null || !expiresAt.isAfter(now);
        if (expired) {
            if (account.getOauthRefreshEncrypted() == null) {
                throw new SocialVerificationException("TOKEN_EXPIRED_NO_REFRESH");
            }
            PlatformApiPort.PlatformToken refreshed = api.refreshAccessToken(
                    tokenCipher.decrypt(account.getOauthRefreshEncrypted()));
            account.storeOAuthTokens(
                    tokenCipher.encrypt(refreshed.accessToken()),
                    refreshed.refreshToken() == null ? null : tokenCipher.encrypt(refreshed.refreshToken()),
                    refreshed.expiresInSeconds() == null ? null : now.plusSeconds(refreshed.expiresInSeconds()),
                    now);
            accounts.save(account);
            accessToken = refreshed.accessToken();
        }

        PlatformApiPort.PlatformVideoInfo info = api.fetchVideoInfo(accessToken, vid);
        return new VideoInfo(kocId, platform.name(), vid, true, info.exists(), info.title(),
                info.description(), info.hashtags(), null);
    }
}
