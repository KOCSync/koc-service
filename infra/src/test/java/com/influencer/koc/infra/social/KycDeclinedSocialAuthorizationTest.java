package com.influencer.koc.infra.social;

import com.influencer.koc.core.application.port.out.KocAuditLogPort;
import com.influencer.koc.core.application.port.out.KycGatewayPort;
import com.influencer.koc.core.application.port.out.OAuthStateStorePort;
import com.influencer.koc.core.application.port.out.PlatformApiPort;
import com.influencer.koc.core.application.port.out.SocialAccountRepositoryPort;
import com.influencer.koc.core.application.port.out.TokenCipherPort;
import com.influencer.koc.core.application.service.ReverifyService;
import com.influencer.koc.core.application.service.SocialOAuthService;
import com.influencer.koc.core.domain.exception.OperationNotPermittedException;
import com.influencer.koc.core.domain.model.PlatformType;
import com.influencer.koc.core.domain.model.SocialAccount;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class KycDeclinedSocialAuthorizationTest {
    static Stream<Arguments> declinedAccounts() {
        return Stream.of(PlatformType.TIKTOK, PlatformType.YOUTUBE, PlatformType.FACEBOOK)
                .flatMap(platform -> Stream.of("DECLINED", "SANDBOX_DECLINED")
                        .map(status -> Arguments.of(platform, status)));
    }

    @ParameterizedTest(name = "{0} rejects {1} at start, callback and reauthorization")
    @MethodSource("declinedAccounts")
    void declinedKycCannotLinkEvenWithAnExistingOAuthState(PlatformType platform, String status) {
        var accounts = mock(SocialAccountRepositoryPort.class);
        var states = mock(OAuthStateStorePort.class);
        var api = mock(PlatformApiPort.class);
        var cipher = mock(TokenCipherPort.class);
        var audit = mock(KocAuditLogPort.class);
        var kyc = mock(KycGatewayPort.class);
        UUID koc = UUID.randomUUID();
        var account = SocialAccount.create(koc, platform, "synthetic-handle", Instant.now());
        when(accounts.findById(account.getId())).thenReturn(Optional.of(account));
        when(kyc.getRecord(koc)).thenReturn(Optional.of(new KycGatewayPort.KycRecord(status, null, null)));
        when(states.consume("previously-issued-state")).thenReturn(
                new OAuthStateStorePort.OAuthState(koc, account.getId(), "synthetic-verifier"));
        var oauth = new SocialOAuthService(accounts, states, Map.of(platform, api), cipher, audit,
                Clock.systemUTC(), null, kyc);
        var reverify = new ReverifyService(accounts, Map.of(platform, api), cipher, audit,
                Clock.systemUTC(), null, kyc);

        assertThatThrownBy(() -> oauth.getAuthorizeUrl(koc, account.getId()))
                .isInstanceOf(OperationNotPermittedException.class);
        if (platform == PlatformType.TIKTOK) {
            assertThatThrownBy(() -> oauth.getPostingAuthorizeUrl(koc, account.getId()))
                    .isInstanceOf(OperationNotPermittedException.class);
        }
        assertThatThrownBy(() -> oauth.handleCallback("synthetic-code", "previously-issued-state"))
                .isInstanceOf(OperationNotPermittedException.class);
        assertThatThrownBy(() -> reverify.reverify(account.getId()))
                .isInstanceOf(OperationNotPermittedException.class);

        verifyNoInteractions(api, cipher, audit);
        verify(accounts, never()).save(any());
        verify(states, never()).save(anyString(), any(), any(), anyString());
    }
}
