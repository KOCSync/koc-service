package com.influencer.koc.infra.social;

import com.influencer.koc.core.application.port.out.*;
import com.influencer.koc.core.application.service.ReverifyService;
import com.influencer.koc.core.domain.exception.SocialReauthorizationException;
import com.influencer.koc.core.domain.model.PlatformType;
import com.influencer.koc.core.domain.model.SocialAccount;
import org.junit.jupiter.api.Test;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class ReverifyReauthorizationTest {
    @Test
    void storedTokensCannotBeUsedToVerifyBeforeKyc() {
        var accounts = mock(SocialAccountRepositoryPort.class);
        var api = mock(PlatformApiPort.class);
        var cipher = mock(TokenCipherPort.class);
        var audit = mock(KocAuditLogPort.class);
        var kyc = mock(KycGatewayPort.class);
        var account = SocialAccount.create(UUID.randomUUID(), PlatformType.TIKTOK, "test", Instant.now());
        account.storeOAuthTokens("encrypted-access", "encrypted-refresh", Instant.now().plusSeconds(3600), Instant.now());
        when(accounts.findById(account.getId())).thenReturn(Optional.of(account));
        when(kyc.getRecord(account.getKocId())).thenReturn(Optional.empty());
        var service = new ReverifyService(accounts, Map.of(PlatformType.TIKTOK, api), cipher, audit, Clock.systemUTC(), null, kyc);

        assertThatThrownBy(() -> service.reverify(account.getId()))
                .isInstanceOf(com.influencer.koc.core.domain.exception.OperationNotPermittedException.class);
        verifyNoInteractions(api, cipher);
        verify(accounts, never()).save(any());
    }

    @Test
    void expiredRefreshMarksOnlyTheAttemptedTokenAndPreservesOtherData() {
        var accounts = mock(SocialAccountRepositoryPort.class);
        var api = mock(PlatformApiPort.class);
        var cipher = mock(TokenCipherPort.class);
        var audit = mock(KocAuditLogPort.class);
        var kyc = mock(KycGatewayPort.class);
        var account = SocialAccount.create(UUID.randomUUID(), PlatformType.TIKTOK, "test", Instant.now());
        account.storeOAuthTokens("encrypted-access", "encrypted-refresh", Instant.EPOCH, Instant.now());
        when(accounts.findById(account.getId())).thenReturn(Optional.of(account));
        when(kyc.getRecord(account.getKocId())).thenReturn(Optional.of(new KycGatewayPort.KycRecord("APPROVED", null, null)));
        when(cipher.decrypt("encrypted-access")).thenReturn("access");
        when(cipher.decrypt("encrypted-refresh")).thenReturn("refresh");
        when(api.refreshAccessToken("refresh")).thenThrow(new SocialReauthorizationException());
        var service = new ReverifyService(accounts, Map.of(PlatformType.TIKTOK, api), cipher, audit, Clock.systemUTC(), null, kyc);
        assertThatThrownBy(() -> service.reverify(account.getId())).isInstanceOf(SocialReauthorizationException.class);
        verify(accounts).markNeedsReauthIfRefreshMatches(account.getId(), "encrypted-refresh");
        verify(accounts, never()).save(any());
    }
}
