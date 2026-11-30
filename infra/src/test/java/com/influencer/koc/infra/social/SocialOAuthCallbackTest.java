package com.influencer.koc.infra.social;

import com.influencer.koc.core.application.port.out.*;
import com.influencer.koc.core.application.service.SocialOAuthService;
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
    private final Instant now = Instant.parse("2026-11-30T00:00:00Z");
    private final UUID kocId = UUID.randomUUID();
    private final SocialAccount account = SocialAccount.create(kocId, PlatformType.TIKTOK, "old", now);
    private final SocialOAuthService service = new SocialOAuthService(accounts, states,
            Map.of(PlatformType.TIKTOK, api), cipher, audit, Clock.fixed(now, ZoneOffset.UTC));

    private void setup(String infoOpenId) {
        when(states.consume("state")).thenReturn(new OAuthStateStorePort.OAuthState(kocId, account.getId(), "verifier"));
        when(accounts.findById(account.getId())).thenReturn(Optional.of(account));
        when(api.exchangeCode("code", "verifier")).thenReturn(new PlatformApiPort.PlatformToken("access", "refresh", 3600L, "open"));
        when(api.fetchUserInfo("access")).thenReturn(new PlatformApiPort.PlatformUserInfo("Creator", 12, 30L, infoOpenId, "union", "avatar"));
        when(cipher.encrypt(anyString())).thenAnswer(invocation -> "encrypted-" + invocation.getArgument(0));
        when(accounts.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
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
        verify(accounts).save(account);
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
