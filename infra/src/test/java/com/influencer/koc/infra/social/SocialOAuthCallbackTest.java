package com.influencer.koc.infra.social;

import com.influencer.koc.core.application.port.out.*;
import com.influencer.koc.core.application.service.SocialOAuthService;
import com.influencer.koc.core.domain.exception.OperationNotPermittedException;
import com.influencer.koc.core.domain.model.PlatformType;
import com.influencer.koc.core.domain.model.SocialAccount;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class SocialOAuthCallbackTest {
    private final SocialAccountRepositoryPort accounts = mock(SocialAccountRepositoryPort.class);
    private final OAuthStateStorePort states = mock(OAuthStateStorePort.class);
    private final PlatformApiPort api = mock(PlatformApiPort.class);
    private final TokenCipherPort cipher = mock(TokenCipherPort.class);
    private final KocAuditLogPort audit = mock(KocAuditLogPort.class);
    private final KycGatewayPort kyc = mock(KycGatewayPort.class);
    private final Instant now = Instant.parse("2026-11-30T00:00:00Z");
    private final UUID kocId = UUID.randomUUID();
    private final SocialAccount account = SocialAccount.create(kocId, PlatformType.TIKTOK, "old", now);
    private final SocialOAuthService service = new SocialOAuthService(accounts, states,
            Map.of(PlatformType.TIKTOK, api), cipher, audit, Clock.fixed(now, ZoneOffset.UTC), null, kyc);

    private void setup(String infoOpenId) {
        when(states.consume("state")).thenReturn(new OAuthStateStorePort.OAuthState(kocId, account.getId(), "verifier"));
        when(accounts.findById(account.getId())).thenReturn(Optional.of(account));
        when(kyc.getRecord(kocId)).thenReturn(Optional.of(new KycGatewayPort.KycRecord("APPROVED", null, null)));
        when(api.exchangeCode("code", "verifier")).thenReturn(new PlatformApiPort.PlatformToken("access", "refresh", 3600L, "open"));
        when(api.fetchUserInfo("access")).thenReturn(new PlatformApiPort.PlatformUserInfo("Creator", 12, 30L, infoOpenId, "union", "avatar", 4L, 7L));
        when(cipher.encrypt(anyString())).thenAnswer(invocation -> "encrypted-" + invocation.getArgument(0));
        when(accounts.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void requiresApprovedKycBeforeStartingOAuthOrGrantingPostingPermission() {
        when(accounts.findById(account.getId())).thenReturn(Optional.of(account));
        when(kyc.getRecord(kocId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getAuthorizeUrl(kocId, account.getId()))
                .isInstanceOf(OperationNotPermittedException.class);
        assertThatThrownBy(() -> service.getPostingAuthorizeUrl(kocId, account.getId()))
                .isInstanceOf(OperationNotPermittedException.class);
        verifyNoInteractions(api, states);
    }

    @Test
    void allowsOAuthToStartAfterKycApproval() {
        when(accounts.findById(account.getId())).thenReturn(Optional.of(account));
        when(kyc.getRecord(kocId)).thenReturn(Optional.of(new KycGatewayPort.KycRecord("APPROVED", null, null)));
        when(api.buildAuthUrl(anyString(), anyString())).thenReturn("https://example.com/authorize");

        assertThat(service.getAuthorizeUrl(kocId, account.getId())).isEqualTo("https://example.com/authorize");
        verify(states).save(anyString(), eq(kocId), eq(account.getId()), anyString());
    }

    @Test
    void rejectsCallbackWhenKycIsNoLongerApproved() {
        when(states.consume("state")).thenReturn(new OAuthStateStorePort.OAuthState(kocId, account.getId(), "verifier"));
        when(accounts.findById(account.getId())).thenReturn(Optional.of(account));
        when(kyc.getRecord(kocId)).thenReturn(Optional.of(new KycGatewayPort.KycRecord("IN_REVIEW", null, null)));

        assertThatThrownBy(() -> service.handleCallback("code", "state"))
                .isInstanceOf(OperationNotPermittedException.class);
        verifyNoInteractions(api);
        verify(accounts, never()).save(any());
    }

    @Test
    void savesVerifiedIdentityAndEncryptedTokens() {
        setup("open");
        SocialAccount saved = service.handleCallback("code", "state");
        assertThat(saved.getKocId()).isEqualTo(kocId);
        assertThat(saved.getOpenId()).isEqualTo("open");
        assertThat(saved.getUnionId()).isEqualTo("union");
        assertThat(saved.getAvatarUrl()).isEqualTo("avatar");
        assertThat(saved.getDisplayName()).isEqualTo("Creator");
        assertThat(saved.getOauthTokenEncrypted()).isEqualTo("encrypted-access");
        assertThat(saved.getOauthRefreshEncrypted()).isEqualTo("encrypted-refresh");
        assertThat(saved.getOauthTokenExpiresAt()).isEqualTo(now.plusSeconds(3600));
        assertThat(saved.getFollowingCount()).isEqualTo(4);
        assertThat(saved.getLikesCount()).isEqualTo(30);
        assertThat(saved.getVideoCount()).isEqualTo(7);
        assertThat(saved.getStatsFetchedAt()).isEqualTo(now);
        verify(accounts).save(account);
    }

    @Test
    void reauthorizationOverwritesTokensForSameIdentity() {
        account.setPlatformIdentity("open", null, null, null);
        account.setNeedsReauth(true);
        account.storeOAuthTokens("old-access", "old-refresh", now, now);
        setup("open");
        service.handleCallback("code", "state");
        assertThat(account.getOauthTokenEncrypted()).isEqualTo("encrypted-access");
        assertThat(account.getOauthRefreshEncrypted()).isEqualTo("encrypted-refresh");
        assertThat(account.isNeedsReauth()).isFalse();
        verify(accounts).save(account);
    }

    @Test
    void reauthorizationRejectsDifferentAccountAndPreservesOldTokens() {
        account.setPlatformIdentity("original", null, null, null);
        account.storeOAuthTokens("old-access", "old-refresh", now, now);
        setup("open");
        assertThatThrownBy(() -> service.handleCallback("code", "state")).isInstanceOf(IllegalStateException.class);
        assertThat(account.getOauthTokenEncrypted()).isEqualTo("old-access");
        verify(accounts, never()).save(any());
    }

    @Test
    void scopeFailureDoesNotOverwriteExistingStatisticsOrTokens() {
        account.setPlatformStats(2L, 3L, 4L, now.minusSeconds(30));
        account.storeOAuthTokens("old-access", "old-refresh", now, now);
        setup("open");
        when(api.fetchUserInfo("access")).thenThrow(new com.influencer.koc.core.domain.exception.SocialScopeException());
        assertThatThrownBy(() -> service.handleCallback("code", "state"))
                .isInstanceOf(com.influencer.koc.core.domain.exception.SocialScopeException.class);
        assertThat(account.getLikesCount()).isEqualTo(3);
        assertThat(account.getOauthTokenEncrypted()).isEqualTo("old-access");
        verify(accounts, never()).save(any());
    }

    @Test
    void rejectsMismatchedIdentityWithoutSaving() {
        setup("different");
        assertThatThrownBy(() -> service.handleCallback("code", "state")).isInstanceOf(IllegalStateException.class);
        verify(accounts, never()).save(any());
    }

    @Test
    void rejectsStateForAnotherOwnerBeforeContactingPlatform() {
        when(states.consume("state")).thenReturn(new OAuthStateStorePort.OAuthState(UUID.randomUUID(), account.getId(), "verifier"));
        when(accounts.findById(account.getId())).thenReturn(Optional.of(account));
        assertThatThrownBy(() -> service.handleCallback("code", "state")).isInstanceOf(RuntimeException.class);
        verifyNoInteractions(api);
        verify(accounts, never()).save(any());
    }
}
