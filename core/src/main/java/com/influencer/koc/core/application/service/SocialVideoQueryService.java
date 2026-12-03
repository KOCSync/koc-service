package com.influencer.koc.core.application.service;

import com.influencer.koc.core.application.port.in.GetSocialVideoQuery;
import com.influencer.koc.core.application.port.out.PlatformApiPort;
import com.influencer.koc.core.application.port.out.SocialAccountRepositoryPort;
import com.influencer.koc.core.application.port.out.SocialPlatformRepositoryPort;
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
    private final SocialPlatformRepositoryPort platforms;

    public SocialVideoQueryService(SocialAccountRepositoryPort accounts,
                                   Map<PlatformType, PlatformApiPort> platformApis,
                                   TokenCipherPort tokenCipher,
                                   Clock clock) {
        this(accounts, platformApis, tokenCipher, clock, null);
    }

    public SocialVideoQueryService(SocialAccountRepositoryPort accounts,
                                   Map<PlatformType, PlatformApiPort> platformApis,
                                   TokenCipherPort tokenCipher,
                                   Clock clock,
                                   SocialPlatformRepositoryPort platforms) {
        this.accounts = Objects.requireNonNull(accounts, "accounts");
        this.platformApis = Objects.requireNonNull(platformApis, "platformApis");
        this.tokenCipher = Objects.requireNonNull(tokenCipher, "tokenCipher");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.platforms = platforms;
    }

    @Override
    public VideoInfo getVideo(UUID kocId, PlatformType platform, String videoId) {
        if (kocId == null || videoId == null || videoId.isBlank()) {
            throw new BadRequestException("kocId và videoId là bắt buộc");
        }
        if (platform == null) {
            throw new BadRequestException("Không hỗ trợ platform video query: null");
        }
        if (platforms != null) {
            var capability = platforms.findByCode(platform).orElse(null);
            if (capability == null || !capability.isEnabled()) {
                return unavailable(kocId, platform, videoId, "PLATFORM_DISABLED");
            }
            if (!capability.isVerificationSupported()) {
                return unavailable(kocId, platform, videoId, "VERIFICATION_NOT_SUPPORTED");
            }
        }
        if (platformApis.get(platform) == null) {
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
            PlatformApiPort.PlatformToken refreshed;
            try {
                refreshed = api.refreshAccessToken(tokenCipher.decrypt(account.getOauthRefreshEncrypted()));
            } catch (com.influencer.koc.core.domain.exception.SocialReauthorizationException
                     | com.influencer.koc.core.domain.exception.SocialScopeException e) {
                accounts.markNeedsReauthIfRefreshMatches(account.getId(), account.getOauthRefreshEncrypted());
                throw e;
            }
            account.storeOAuthTokens(
                    tokenCipher.encrypt(refreshed.accessToken()),
                    refreshed.refreshToken() == null ? null : tokenCipher.encrypt(refreshed.refreshToken()),
                    refreshed.expiresInSeconds() == null ? null : now.plusSeconds(refreshed.expiresInSeconds()),
                    now);
            accounts.save(account);
            accessToken = refreshed.accessToken();
        }

        PlatformApiPort.PlatformVideoInfo info;
        try {
            info = api.fetchVideoInfo(accessToken, vid);
        } catch (com.influencer.koc.core.domain.exception.SocialReauthorizationException
                 | com.influencer.koc.core.domain.exception.SocialScopeException e) {
            accounts.markNeedsReauthIfRefreshMatches(account.getId(), account.getOauthRefreshEncrypted());
            throw e;
        }
        return new VideoInfo(kocId, platform.name(), vid, true, info.exists(), info.title(),
                info.description(), info.hashtags(), null,
                info.viewCount(), info.likeCount(), info.commentCount(), info.shareCount());
    }

    private static VideoInfo unavailable(UUID kocId, PlatformType platform, String videoId, String reason) {
        return new VideoInfo(kocId, platform == null ? null : platform.name(), videoId, false, false,
                null, null, List.of(), reason, null, null, null, null);
    }

    @Override
    public PlatformApiPort.VideoPage listTikTokVideos(UUID kocId, UUID accountId, Long cursor, int maxCount) {
        if (maxCount < 1 || maxCount > 20 || (cursor != null && cursor < 0)) {
            throw new BadRequestException("maxCount phải từ 1 đến 20 và cursor không âm");
        }
        SocialAccount account = accounts.findById(accountId)
                .orElseThrow(() -> new com.influencer.koc.core.domain.exception.SocialAccountNotFoundException(accountId));
        if (!account.getKocId().equals(kocId)) {
            throw new com.influencer.koc.core.domain.exception.OperationNotPermittedException("Bạn không sở hữu tài khoản này");
        }
        if (account.getPlatform() != PlatformType.TIKTOK || account.getOauthTokenEncrypted() == null) {
            throw new BadRequestException("Vui lòng xác thực tài khoản TikTok trước");
        }
        PlatformApiPort api = platformApis.get(PlatformType.TIKTOK);
        Instant now = clock.instant();
        String accessToken = tokenCipher.decrypt(account.getOauthTokenEncrypted());
        if (account.getOauthTokenExpiresAt() == null || !account.getOauthTokenExpiresAt().isAfter(now)) {
            if (account.getOauthRefreshEncrypted() == null) {
                accounts.markNeedsReauthIfRefreshMatches(account.getId(), null);
                throw new com.influencer.koc.core.domain.exception.SocialReauthorizationException();
            }
            PlatformApiPort.PlatformToken refreshed;
            try {
                refreshed = api.refreshAccessToken(tokenCipher.decrypt(account.getOauthRefreshEncrypted()));
            } catch (com.influencer.koc.core.domain.exception.SocialReauthorizationException e) {
                accounts.markNeedsReauthIfRefreshMatches(account.getId(), account.getOauthRefreshEncrypted());
                throw e;
            }
            if (refreshed.openId() != null && account.getOpenId() != null && !account.getOpenId().equals(refreshed.openId())) {
                throw new IllegalStateException("TikTok account identity mismatch");
            }
            account.storeOAuthTokens(tokenCipher.encrypt(refreshed.accessToken()),
                    refreshed.refreshToken() == null ? null : tokenCipher.encrypt(refreshed.refreshToken()),
                    refreshed.expiresInSeconds() == null ? null : now.plusSeconds(refreshed.expiresInSeconds()), now);
            accounts.save(account);
            accessToken = refreshed.accessToken();
        }
        return api.listVideos(accessToken, cursor, maxCount);
    }
}
