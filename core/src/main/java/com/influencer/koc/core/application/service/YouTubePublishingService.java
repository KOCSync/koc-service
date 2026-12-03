package com.influencer.koc.core.application.service;

import com.influencer.koc.core.application.port.out.*;
import com.influencer.koc.core.domain.exception.*;
import com.influencer.koc.core.domain.model.PlatformType;
import java.time.Clock;
import java.util.UUID;

/** Credentials and KYC never leave this service; every resumed operation rechecks eligibility. */
public final class YouTubePublishingService {
    public static final String UPLOAD = "https://www.googleapis.com/auth/youtube.upload";
    public static final String ANALYTICS = "https://www.googleapis.com/auth/yt-analytics.readonly";
    private final SocialAccountRepositoryPort accounts;
    private final KycGatewayPort kyc;
    private final TokenCipherPort cipher;
    private final ReverifyService refresh;
    private final YouTubePublishingPort provider;
    private final Clock clock;

    public YouTubePublishingService(SocialAccountRepositoryPort accounts, KycGatewayPort kyc,
            TokenCipherPort cipher, ReverifyService refresh, YouTubePublishingPort provider, Clock clock) {
        this.accounts = accounts; this.kyc = kyc; this.cipher = cipher;
        this.refresh = refresh; this.provider = provider; this.clock = clock;
    }

    private record Credentials(String token, String channel) { }
    private Credentials credentials(UUID kocId, UUID accountId, String scope) {
        var a = accounts.findById(accountId).orElseThrow(() -> new SocialAccountNotFoundException(accountId));
        if (!a.getKocId().equals(kocId)) throw new OperationNotPermittedException("Bạn không sở hữu kênh này");
        KycFacadeService.requireApproved(kyc, kocId);
        if (a.getPlatform() != PlatformType.YOUTUBE || a.getVerifiedAt() == null || a.getOpenId() == null || a.getOpenId().isBlank()
                || a.getOauthTokenEncrypted() == null || a.getOauthRefreshEncrypted() == null || a.isNeedsReauth()) {
            throw new YouTubePublishingPort.Failure("REAUTH_REQUIRED");
        }
        if (!a.hasScope(scope)) throw new YouTubePublishingPort.Failure("PERMISSION_REQUIRED");
        provider.requireEnabled();
        if (a.getOauthTokenExpiresAt() == null || !a.getOauthTokenExpiresAt().isAfter(clock.instant().plusSeconds(60))) {
            try { a = refresh.reverify(accountId); }
            catch (SocialReauthorizationException e) { throw new YouTubePublishingPort.Failure("REAUTH_REQUIRED"); }
            catch (SocialScopeException e) { throw new YouTubePublishingPort.Failure("PERMISSION_REQUIRED"); }
            if (!a.hasScope(scope)) throw new YouTubePublishingPort.Failure("PERMISSION_REQUIRED");
        }
        return new Credentials(cipher.decrypt(a.getOauthTokenEncrypted()), a.getOpenId());
    }

    public void check(UUID koc, UUID account) { credentials(koc, account, UPLOAD); }
    public String initiate(UUID koc, UUID account, YouTubePublishingPort.Settings settings, long size) {
        if (settings == null || !settings.consent() || settings.title() == null || settings.title().isBlank()
                || settings.title().length() > 100 || settings.description() == null || settings.description().length() > 5000
                || settings.privacy() == null || !java.util.Set.of("private", "unlisted", "public").contains(settings.privacy())
                || size <= 0 || size > 100L * 1024 * 1024) throw new BadRequestException("Thông tin đăng YouTube không hợp lệ");
        return provider.initiate(koc, credentials(koc, account, UPLOAD).token(), settings, size);
    }
    public YouTubePublishingPort.Progress probe(UUID koc, UUID account, String session, long size) {
        return provider.probe(credentials(koc, account, UPLOAD).token(), session, size);
    }
    public YouTubePublishingPort.Progress upload(UUID koc, UUID account, String session, long size, long offset, byte[] bytes) {
        return provider.upload(credentials(koc, account, UPLOAD).token(), session, size, offset, bytes);
    }
    public YouTubePublishingPort.Video status(UUID koc, UUID account, String video) {
        var c = credentials(koc, account, UPLOAD);
        return provider.status(c.token(), video, c.channel());
    }
    public java.util.List<YouTubePublishingPort.AnalyticsDay> analytics(UUID koc, UUID account, String video, String start, String end) {
        var c = credentials(koc, account, ANALYTICS);
        provider.status(c.token(), video, c.channel());
        var first = java.time.LocalDate.parse(start); var last = java.time.LocalDate.parse(end);
        if (last.isBefore(first) || first.plusDays(366).isBefore(last)) throw new BadRequestException("Khoảng ngày không hợp lệ");
        return provider.analytics(c.token(), video, start, end);
    }
}
