package com.influencer.koc.core.application.service;

import com.influencer.koc.core.application.port.in.GetTikTokVideoQuery;
import com.influencer.koc.core.application.port.in.KocSearchCriteria;
import com.influencer.koc.core.application.port.out.SocialAccountRepositoryPort;
import com.influencer.koc.core.application.port.out.TikTokApiPort;
import com.influencer.koc.core.application.port.out.TokenCipherPort;
import com.influencer.koc.core.domain.exception.BadRequestException;
import com.influencer.koc.core.domain.model.PlatformType;
import com.influencer.koc.core.domain.model.SocialAccount;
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
 * BIZ-5 — tra cứu video TikTok cho final-verify:
 * đủ token → fetch (refresh nếu hết hạn); thiếu token → available=false + lý do.
 */
class TikTokVideoQueryServiceTest {

    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");
    private static final UUID KOC_ID = UUID.randomUUID();
    private static final String VIDEO_ID = "7123456789012345678";

    private final FakeAccounts accounts = new FakeAccounts();
    private final FakeTikTokApi tikTokApi = new FakeTikTokApi();
    private final FakeCipher cipher = new FakeCipher();

    private TikTokVideoQueryService service() {
        return new TikTokVideoQueryService(accounts, tikTokApi, cipher,
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private SocialAccount givenTiktokAccount(String tokenEncrypted, String refreshEncrypted,
                                             Instant expiresAt) {
        SocialAccount account = SocialAccount.restore(UUID.randomUUID(), KOC_ID,
                PlatformType.TIKTOK, "@koc", 1000, new BigDecimal("4.50"),
                SocialAccount.Source.OAUTH_TIKTOK, NOW.minus(Duration.ofDays(1)),
                tokenEncrypted, refreshEncrypted, expiresAt,
                NOW.minus(Duration.ofDays(30)), NOW.minus(Duration.ofDays(1)));
        accounts.save(account);
        return account;
    }

    @Test
    void khongCoTikTokAccount_throwException() {
        assertThatThrownBy(() -> service().getVideo(KOC_ID, VIDEO_ID))
                .isInstanceOf(com.influencer.koc.core.domain.exception.TikTokVerificationException.class)
                .hasMessageContaining("NO_TIKTOK_ACCOUNT");
        assertThat(tikTokApi.refreshCalls).isZero();
    }

    @Test
    void coAccountNhungChuaLinkToken_throwException() {
        givenTiktokAccount(null, null, null);

        assertThatThrownBy(() -> service().getVideo(KOC_ID, VIDEO_ID))
                .isInstanceOf(com.influencer.koc.core.domain.exception.TikTokVerificationException.class)
                .hasMessageContaining("NO_TOKEN");
    }

    @Test
    void tokenHetHanKhongRefreshToken_throwException() {
        givenTiktokAccount("enc:access-1", null, NOW.minus(Duration.ofHours(1)));

        assertThatThrownBy(() -> service().getVideo(KOC_ID, VIDEO_ID))
                .isInstanceOf(com.influencer.koc.core.domain.exception.TikTokVerificationException.class)
                .hasMessageContaining("NO_REFRESH");
    }

    @Test
    void tokenHetHanCoRefresh_refreshRoiFetch() {
        SocialAccount account = givenTiktokAccount("enc:access-1", "enc:refresh-1",
                NOW.minus(Duration.ofHours(1)));
        tikTokApi.refreshResult = new TikTokApiPort.TikTokToken("access-new", "refresh-new", 3600L);
        tikTokApi.videoResult = new TikTokApiPort.TikTokVideoInfo(VIDEO_ID, true, "Review son kem", null, List.of());

        GetTikTokVideoQuery.VideoInfo result = service().getVideo(KOC_ID, VIDEO_ID);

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
        givenTiktokAccount("enc:access-1", "enc:refresh-1", NOW.plus(Duration.ofHours(2)));
        tikTokApi.videoResult = new TikTokApiPort.TikTokVideoInfo(VIDEO_ID, false, null, null, List.of());

        GetTikTokVideoQuery.VideoInfo result = service().getVideo(KOC_ID, VIDEO_ID);

        assertThat(result.available()).isTrue();
        assertThat(result.exists()).isFalse();
        assertThat(tikTokApi.refreshCalls).isZero();
        assertThat(tikTokApi.lastFetchedAccessToken).isEqualTo("access-1");
    }

    @Test
    void videoDaXoa_existsFalse() {
        givenTiktokAccount("enc:access-1", null, NOW.plus(Duration.ofHours(2)));
        tikTokApi.videoResult = new TikTokApiPort.TikTokVideoInfo(VIDEO_ID, false, null, null, List.of());

        GetTikTokVideoQuery.VideoInfo result = service().getVideo(KOC_ID, VIDEO_ID);

        assertThat(result.available()).isTrue();
        assertThat(result.exists()).isFalse();
        assertThat(result.title()).isNull();
    }

    @Test
    void thieuParam_blok() {
        assertThatThrownBy(() -> service().getVideo(null, VIDEO_ID))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service().getVideo(KOC_ID, "  "))
                .isInstanceOf(BadRequestException.class);
    }

    // ===== fakes =====

    private static final class FakeAccounts implements SocialAccountRepositoryPort {
        final Map<UUID, SocialAccount> rows = new HashMap<>();

        @Override public SocialAccount save(SocialAccount account) { rows.put(account.getId(), account); return account; }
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

    private static final class FakeTikTokApi implements TikTokApiPort {
        int refreshCalls;
        TikTokToken refreshResult;
        TikTokVideoInfo videoResult;
        String lastFetchedAccessToken;

        @Override public String buildAuthUrl(String state, String codeChallenge) { return null; }
        @Override public TikTokToken exchangeCode(String code, String codeVerifier) { return null; }
        @Override public TikTokToken refreshAccessToken(String refreshToken) { refreshCalls++; return refreshResult; }
        @Override public TikTokUserInfo fetchUserInfo(String accessToken) { return null; }
        @Override public TikTokVideoInfo fetchVideoInfo(String accessToken, String videoId) {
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
