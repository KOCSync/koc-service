package com.influencer.koc.infra.social;

import com.influencer.koc.core.application.port.out.*;
import com.influencer.koc.core.application.service.ReverifyService;
import com.influencer.koc.core.application.service.SocialOAuthService;
import com.influencer.koc.core.domain.exception.OperationNotPermittedException;
import com.influencer.koc.core.domain.exception.SocialReauthorizationException;
import com.influencer.koc.core.domain.model.PlatformType;
import com.influencer.koc.core.domain.model.SocialAccount;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class YouTubeOAuthFlowTest {
    private final SocialAccountRepositoryPort accounts = mock(SocialAccountRepositoryPort.class);
    private final OAuthStateStorePort states = mock(OAuthStateStorePort.class);
    private final PlatformApiPort api = mock(PlatformApiPort.class);
    private final TokenCipherPort cipher = mock(TokenCipherPort.class);
    private final KocAuditLogPort audit = mock(KocAuditLogPort.class);
    private final KycGatewayPort kyc = mock(KycGatewayPort.class);
    private final Instant now = Instant.parse("2026-12-02T00:00:00Z");
    private final Clock clock = Clock.fixed(now, ZoneOffset.UTC);
    private final UUID koc = UUID.randomUUID();
    private final SocialAccount account = SocialAccount.create(koc, PlatformType.YOUTUBE, "@input", now);
    private final SocialOAuthService oauth = new SocialOAuthService(accounts, states, Map.of(PlatformType.YOUTUBE, api), cipher, audit, clock, null, kyc);
    private final ReverifyService reverify = new ReverifyService(accounts, Map.of(PlatformType.YOUTUBE, api), cipher, audit, clock, null, kyc);

    @BeforeEach void setup() {
        when(accounts.findById(account.getId())).thenReturn(Optional.of(account));
        when(kyc.getRecord(koc)).thenReturn(Optional.of(new KycGatewayPort.KycRecord("APPROVED", null, null)));
        when(states.consume("state")).thenReturn(new OAuthStateStorePort.OAuthState(koc, account.getId(), "verifier"));
        when(api.exchangeCode("code", "verifier")).thenReturn(new PlatformApiPort.PlatformToken("access", "refresh", 3600L));
        when(api.fetchUserInfo(anyString())).thenReturn(new PlatformApiPort.PlatformUserInfo("Channel title", 123, null, "UCchannel", null, "avatar", null, 4L));
        when(cipher.encrypt(anyString())).thenAnswer(i -> "encrypted-" + i.getArgument(0));
        when(cipher.decrypt(anyString())).thenAnswer(i -> i.getArgument(0));
        when(accounts.save(any())).thenAnswer(i -> i.getArgument(0));
    }

    @Test void usesGoogleBase64UrlPkceInsteadOfTikTokHex() throws Exception {
        oauth.getAuthorizeUrl(koc, account.getId());
        var verifier = ArgumentCaptor.forClass(String.class);
        verify(states).save(anyString(), eq(koc), eq(account.getId()), verifier.capture());
        String expected = Base64.getUrlEncoder().withoutPadding().encodeToString(
                MessageDigest.getInstance("SHA-256").digest(verifier.getValue().getBytes(StandardCharsets.US_ASCII)));
        verify(api).buildAuthUrl(anyString(), eq(expected));
    }

    @Test void storesChannelIdentityStatsAndEncryptedTokens() {
        account.setNeedsReauth(true);
        var saved = oauth.handleCallback("code", "state");
        assertThat(saved.getSource()).isEqualTo(SocialAccount.Source.OAUTH_YOUTUBE);
        assertThat(saved.getOpenId()).isEqualTo("UCchannel");
        assertThat(saved.getHandle()).isEqualTo("UCchannel");
        assertThat(saved.getDisplayName()).isEqualTo("Channel title");
        assertThat(saved.getFollowersCount()).isEqualTo(123);
        assertThat(saved.getVideoCount()).isEqualTo(4);
        assertThat(saved.getStatsFetchedAt()).isEqualTo(now);
        assertThat(saved.getOauthTokenEncrypted()).isEqualTo("encrypted-access");
        assertThat(saved.getOauthRefreshEncrypted()).isEqualTo("encrypted-refresh");
        assertThat(saved.getOauthTokenExpiresAt()).isEqualTo(now.plusSeconds(3600));
        assertThat(saved.isNeedsReauth()).isFalse();
    }

    @Test void reauthorizationCannotReplaceAnExistingChannel() {
        account.setPlatformIdentity("original", null, null, null);
        account.storeOAuthTokens("old-access", "old-refresh", now, now);
        assertThatThrownBy(() -> oauth.handleCallback("code", "state")).hasMessage("YouTube account identity mismatch");
        assertThat(account.getOauthTokenEncrypted()).isEqualTo("old-access");
        verify(accounts, never()).save(any());
    }

    @Test void reauthorizationPreservesRefreshTokenWhenGoogleOmitsIt() {
        account.setPlatformIdentity("UCchannel", null, null, null);
        account.storeOAuthTokens("old-access", "old-refresh", now, now);
        when(api.exchangeCode("code", "verifier")).thenReturn(new PlatformApiPort.PlatformToken("new", null, 3600L));
        oauth.handleCallback("code", "state");
        assertThat(account.getOauthTokenEncrypted()).isEqualTo("encrypted-new");
        assertThat(account.getOauthRefreshEncrypted()).isEqualTo("old-refresh");
    }

    @Test void sandboxKycCannotStartOrCompleteYouTubeAuthorization() {
        when(kyc.getRecord(koc)).thenReturn(Optional.of(new KycGatewayPort.KycRecord("SANDBOX_APPROVED", null, null)));
        assertThatThrownBy(() -> oauth.getAuthorizeUrl(koc, account.getId())).isInstanceOf(OperationNotPermittedException.class);
        assertThatThrownBy(() -> oauth.handleCallback("code", "state")).isInstanceOf(OperationNotPermittedException.class);
        verifyNoInteractions(api);
    }

    @Test void expiredRefreshTokenMarksAccountForReconnectWithoutErasingStats() {
        account.applyOAuthData(SocialAccount.Source.OAUTH_YOUTUBE, "UCchannel", 123, null, now);
        account.storeOAuthTokens("old-access", "old-refresh", now.minusSeconds(1), now);
        when(api.refreshAccessToken("old-refresh")).thenThrow(new SocialReauthorizationException("YouTube"));
        assertThatThrownBy(() -> reverify.reverify(account.getId())).isInstanceOf(SocialReauthorizationException.class);
        verify(accounts).markNeedsReauthIfRefreshMatches(account.getId(), "old-refresh");
        verify(accounts, never()).save(any());
        assertThat(account.getFollowersCount()).isEqualTo(123);
    }

    @Test void failedAccessAfterTokenRotationMarksThePersistedRefreshVersionForReconnect() {
        account.storeOAuthTokens("old-access", "old-refresh", now.minusSeconds(1), now);
        when(api.refreshAccessToken("old-refresh")).thenReturn(new PlatformApiPort.PlatformToken("new-access", "new-refresh", 3600L));
        when(api.fetchUserInfo("new-access")).thenThrow(new SocialReauthorizationException("YouTube"));
        assertThatThrownBy(() -> reverify.reverify(account.getId())).isInstanceOf(SocialReauthorizationException.class);
        verify(accounts).markNeedsReauthIfRefreshMatches(account.getId(), "old-refresh");
        verify(accounts, never()).save(any());
    }
}
