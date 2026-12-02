package com.influencer.koc.api.web;

import com.influencer.koc.core.application.port.in.GetKocProfileQuery;
import com.influencer.koc.core.application.port.in.GetKycQuery;
import com.influencer.koc.core.application.port.in.ManageKycSessionUseCase;
import com.influencer.koc.core.application.port.out.KycGatewayPort;
import com.influencer.koc.core.domain.model.KocProfile;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import java.util.UUID;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class KycControllerHostedSessionTest {
    private final GetKocProfileQuery profiles = mock(GetKocProfileQuery.class);
    private final KycGatewayPort gateway = mock(KycGatewayPort.class);
    private final KycController controller = new KycController(mock(ManageKycSessionUseCase.class),
            mock(GetKycQuery.class), profiles, gateway);

    @Test
    void eachAuthenticatedUserStartsVerificationForTheirOwnKocProfile() {
        for (int i = 0; i < 2; i++) {
            UUID userId = UUID.randomUUID();
            UUID kocId = UUID.randomUUID();
            var profile = mock(KocProfile.class);
            when(profile.getId()).thenReturn(kocId);
            when(profiles.getMine(userId)).thenReturn(profile);
            var session = new KycGatewayPort.HostedSession("session-" + i,
                    "https://verify.didit.me/session/test", "sandbox", "SANDBOX_NOT_STARTED");
            when(gateway.startSession(kocId)).thenReturn(session);
            assertThat(controller.start(jwt(userId))).isSameAs(session);
            verify(gateway).startSession(kocId);
            verify(gateway, never()).startSession(userId);
        }
    }

    @Test
    void missingProfileCannotCreateAnUnboundVerification() {
        UUID userId = UUID.randomUUID();
        when(profiles.getMine(userId)).thenThrow(new IllegalStateException("profile missing"));
        assertThatThrownBy(() -> controller.start(jwt(userId))).isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(gateway);
    }

    private Jwt jwt(UUID userId) {
        return Jwt.withTokenValue("test").header("alg", "RS256").subject(userId.toString()).build();
    }
}
