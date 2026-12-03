package com.influencer.koc.core.application.service;

import com.influencer.koc.core.application.port.in.GetSocialVideoQuery;
import com.influencer.koc.core.application.port.in.KocSearchCriteria;
import com.influencer.koc.core.application.port.out.PlatformApiPort;
import com.influencer.koc.core.application.port.out.SocialAccountRepositoryPort;
import com.influencer.koc.core.application.port.out.SocialPlatformRepositoryPort;
import com.influencer.koc.core.application.port.out.TokenCipherPort;
import com.influencer.koc.core.domain.exception.BadRequestException;
import com.influencer.koc.core.domain.exception.SocialVerificationException;
import com.influencer.koc.core.domain.model.PlatformType;
import com.influencer.koc.core.domain.model.SocialAccount;
import com.influencer.koc.core.domain.model.SocialPlatform;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * BIZ-5 (multi-platform) — tra cứu bài MXH cho final-verify:
 * đủ token → fetch (refresh nếu hết hạn); thiếu token → available=false + lý do;
 * dispatch đúng adapter theo platform (TikTok ban đầu / Facebook sau).
 */
class SocialVideoQueryServiceTest {

    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");
    private static final UUID KOC_ID = UUID.randomUUID();
    private static final String VIDEO_ID = "7123456789012345678";

    private final FakeAccounts accounts = new FakeAccounts();
    private final FakePlatformApi tikTokApi = new FakePlatformApi(PlatformType.TIKTOK);
    private final FakePlatformApi facebookApi = new FakePlatformApi(PlatformType.FACEBOOK);
    private final FakeCipher cipher = new FakeCipher();

    private SocialVideoQueryService service() {
        return new SocialVideoQueryService(accounts,
                Map.of(PlatformType.TIKTOK, tikTokApi, PlatformType.FACEBOOK, facebookApi),
                cipher, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private SocialAccount givenAccount(String tokenEncrypted, String refreshEncrypted,
                                       Instant expiresAt) {
        return givenAccount(PlatformType.TIKTOK, tokenEncrypted, refreshEncrypted, expiresAt);
    }

    private SocialAccount givenAccount(PlatformType platform, String tokenEncrypted,
                                       String refreshEncrypted, Instant expiresAt) {
        SocialAccount account = SocialAccount.restore(UUID.randomUUID(), KOC_ID,
                platform, "@koc", 1000, new BigDecimal("4.50"),
                SocialAccount.Source.oauthSourceFor(platform), NOW.minus(Duration.ofDays(1)),
                tokenEncrypted, refreshEncrypted, expiresAt,
                NOW.minus(Duration.ofDays(30)), NOW.minus(Duration.ofDays(1)));
        accounts.save(account);
        return account;
    }

    @Test
    void khongCoAccountPlatform_testDuongMoiThem() {
        // FACEBOOK: không có account (registry facebook-api vẫn được giữ nguyên) → fail-safe.
        assertThatThrownBy(() -> service().getVideo(KOC_ID, PlatformType.FACEBOOK, VIDEO_ID))
                .isInstanceOf(SocialVerificationException.class)
                .hasMessageContaining("NO_FACEBOOK_ACCOUNT");
        assertThat(facebookApi.refreshCalls).isZero();
    }

    @Test
    void khongCoTikTokAccount_throwException() {
        assertThatThrownBy(() -> service().getVideo(KOC_ID, PlatformType.TIKTOK, VIDEO_ID))
                .isInstanceOf(SocialVerificationException.class)
                .hasMessageContaining("NO_TIKTOK_ACCOUNT");
        assertThat(tikTokApi.refreshCalls).isZero();
    }

    @Test
    void coAccountNhungChuaLinkToken_throwException() {
        givenAccount(null, null, null);

        assertThatThrownBy(() -> service().getVideo(KOC_ID, PlatformType.TIKTOK, VIDEO_ID))
                .isInstanceOf(SocialVerificationException.class)
                .hasMessageContaining("NO_TOKEN");
    }

    @Test
    void tokenHetHanKhongRefreshToken_throwException() {
        givenAccount("enc:access-1", null, NOW.minus(Duration.ofHours(1)));

        assertThatThrownBy(() -> service().getVideo(KOC_ID, PlatformType.TIKTOK, VIDEO_ID))
                .isInstanceOf(SocialVerificationException.class)
                .hasMessageContaining("NO_REFRESH");
    }

    @Test
    void tokenHetHanCoRefresh_refreshRoiFetch() {
        SocialAccount account = givenAccount("enc:access-1", "enc:refresh-1",
                NOW.minus(Duration.ofHours(1)));
        tikTokApi.refreshResult = new PlatformApiPort.PlatformToken("access-new", "refresh-new", 3600L);
        tikTokApi.videoResult = new PlatformApiPort.PlatformVideoInfo(VIDEO_ID, true, "Review son kem", null, List.of());

        GetSocialVideoQuery.VideoInfo result = service().getVideo(KOC_ID, PlatformType.TIKTOK, VIDEO_ID);

        assertThat(result.available()).isTrue();
        assertThat(result.exists()).isTrue();
        assertThat(result.title()).isEqualTo("Review son kem");
        assertThat(tikTokApi.refreshCalls).isEqualTo(1);
        assertThat(tikTokApi.lastFetchedAccessToken).isEqualTo("access-new");
        // Token moi da duoc luu (ma hoa lai) vao account.
        SocialAccount reloaded = accounts.rows.get(account.getId());
        assertThat(reloaded.getOauthTokenEncrypted()).isEqualTo("enc:access-new");
        assertThat(reloaded.getOauthRefreshEncrypted()).isEqualTo("enc:refresh-new");
    }

    @Test
    void tokenVanConHan_khongRefresh_trucTiepFetch() {
        givenAccount("enc:access-1", "enc:refresh-1", NOW.plus(Duration.ofHours(2)));
        tikTokApi.videoResult = new PlatformApiPort.PlatformVideoInfo(VIDEO_ID, false, null, null, List.of());

        GetSocialVideoQuery.VideoInfo result = service().getVideo(KOC_ID, PlatformType.TIKTOK, VIDEO_ID);

        assertThat(result.available()).isTrue();
        assertThat(result.exists()).isFalse();
        assertThat(tikTokApi.refreshCalls).isZero();
        assertThat(tikTokApi.lastFetchedAccessToken).isEqualTo("access-1");
    }

    @Test
    void videoDaXoa_existsFalse() {
        givenAccount("enc:access-1", null, NOW.plus(Duration.ofHours(2)));
        tikTokApi.videoResult = new PlatformApiPort.PlatformVideoInfo(VIDEO_ID, false, null, null, List.of());

        GetSocialVideoQuery.VideoInfo result = service().getVideo(KOC_ID, PlatformType.TIKTOK, VIDEO_ID);

        assertThat(result.available()).isTrue();
        assertThat(result.exists()).isFalse();
        assertThat(result.title()).isNull();
    }

    @Test
    void facebookDispatch_goiDungAdapter() {
        givenAccount(PlatformType.FACEBOOK, "enc:fb-access", null, NOW.plus(Duration.ofHours(2)));
        facebookApi.videoResult = new PlatformApiPort.PlatformVideoInfo("1023948301", true,
                null, "Review sản phẩm DM mình #review", List.of());

        GetSocialVideoQuery.VideoInfo result = service().getVideo(KOC_ID, PlatformType.FACEBOOK, "1023948301");

        assertThat(result.available()).isTrue();
        assertThat(result.exists()).isTrue();
        assertThat(result.platform()).isEqualTo("FACEBOOK");
        assertThat(result.description()).contains("Review");
        assertThat(tikTokApi.lastFetchedAccessToken).isNull();
        assertThat(facebookApi.lastFetchedAccessToken).isEqualTo("fb-access");
    }

    @Test
    void verificationKhongHoTro_khongGoiAdapter() {
        givenAccount(PlatformType.FACEBOOK, "enc:fb-access", null, NOW.plus(Duration.ofHours(2)));
        SocialPlatform facebook = SocialPlatform.restore(PlatformType.FACEBOOK, "Facebook", true,
                false, NOW, NOW);
        SocialPlatformRepositoryPort catalog = new SocialPlatformRepositoryPort() {
            @Override public List<SocialPlatform> findAll() { return List.of(facebook); }
            @Override public Optional<SocialPlatform> findByCode(PlatformType code) {
                return code == PlatformType.FACEBOOK ? Optional.of(facebook) : Optional.empty();
            }
            @Override public SocialPlatform save(SocialPlatform platform) { return platform; }
        };
        SocialVideoQueryService subject = new SocialVideoQueryService(accounts,
                Map.of(PlatformType.FACEBOOK, facebookApi), cipher,
                Clock.fixed(NOW, ZoneOffset.UTC), catalog);

        GetSocialVideoQuery.VideoInfo result = subject.getVideo(KOC_ID, PlatformType.FACEBOOK, "123");

        assertThat(result.available()).isFalse();
        assertThat(result.reason()).isEqualTo("VERIFICATION_NOT_SUPPORTED");
        assertThat(facebookApi.lastFetchedAccessToken).isNull();
    }

    @Test
    void thieuParam_blok() {
        assertThatThrownBy(() -> service().getVideo(null, PlatformType.TIKTOK, VIDEO_ID))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service().getVideo(KOC_ID, PlatformType.TIKTOK, "  "))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void youtubeAuthorizationFailuresRequireReauthorizationWithoutClearingStoredTokens() {
        for (RuntimeException error : List.of(
                new com.influencer.koc.core.domain.exception.SocialReauthorizationException("YouTube"),
                new com.influencer.koc.core.domain.exception.SocialScopeException("YouTube"))) {
            accounts.rows.clear();
            SocialAccount account = givenAccount(PlatformType.YOUTUBE, "enc:access", "enc:refresh", NOW.plusSeconds(3600));
            FakePlatformApi youtube = new FakePlatformApi(PlatformType.YOUTUBE);
            youtube.failure = error;
            var subject = new SocialVideoQueryService(accounts, Map.of(PlatformType.YOUTUBE, youtube), cipher, Clock.fixed(NOW, ZoneOffset.UTC));
            assertThatThrownBy(() -> subject.getVideo(KOC_ID, PlatformType.YOUTUBE, "abcdefghijk")).isSameAs(error);
            assertThat(account.isNeedsReauth()).isTrue();
            assertThat(account.getOauthTokenEncrypted()).isEqualTo("enc:access");
            assertThat(account.getOauthRefreshEncrypted()).isEqualTo("enc:refresh");
        }
    }

    // ===== fakes =====

    private static final class FakeAccounts implements SocialAccountRepositoryPort {
        final Map<UUID, SocialAccount> rows = new HashMap<>();

        @Override public SocialAccount save(SocialAccount account) { rows.put(account.getId(), account); return account; }
        @Override public boolean markNeedsReauthIfRefreshMatches(UUID id, String token) {
            SocialAccount account = rows.get(id);
            if (account == null || !java.util.Objects.equals(account.getOauthRefreshEncrypted(), token)) return false;
            account.setNeedsReauth(true);
            return true;
        }
        @Override public Optional<SocialAccount> findById(UUID id) { return Optional.ofNullable(rows.get(id)); }
        @Override public List<SocialAccount> findByKocId(UUID kocId) {
            return rows.values().stream().filter(a -> kocId.equals(a.getKocId())).toList();
        }
        @Override public List<SocialAccount> findByKocIdIn(Collection<UUID> kocIds) {
            return rows.values().stream().filter(a -> kocIds.contains(a.getKocId())).toList();
        }
        @Override public void deleteById(UUID id) { rows.remove(id); }
        @Override public Set<UUID> findKocIdsMatching(KocSearchCriteria criteria) { return Set.of(); }
        @Override public List<SocialAccount> findReverifyTargets() { return List.of(); }
    }

    private static final class FakePlatformApi implements PlatformApiPort {
        private final PlatformType platformType;
        int refreshCalls;
        PlatformToken refreshResult;
        PlatformVideoInfo videoResult;
        String lastFetchedAccessToken;
        RuntimeException failure;

        FakePlatformApi(PlatformType platformType) {
            this.platformType = platformType;
        }

        @Override public PlatformType platform() { return platformType; }
        @Override public String buildAuthUrl(String state, String codeChallenge) { return null; }
        @Override public PlatformToken exchangeCode(String code, String codeVerifier) { return null; }
        @Override public PlatformToken refreshAccessToken(String refreshToken) { refreshCalls++; return refreshResult; }

        @Override public PlatformUserInfo fetchUserInfo(String accessToken) { return null; }
        @Override public PlatformVideoInfo fetchVideoInfo(String accessToken, String videoId) {
            if (failure != null) throw failure;
            lastFetchedAccessToken = accessToken;
            return videoResult;
        }
    }

    private static final class FakeCipher implements TokenCipherPort {
        @Override public String encrypt(String plain) { return "enc:" + plain; }
        @Override public String decrypt(String encrypted) {
            return encrypted != null && encrypted.startsWith("enc:")
                    ? encrypted.substring(4) : encrypted;
        }
    }
}
