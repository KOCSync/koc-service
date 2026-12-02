package com.influencer.koc;

import com.influencer.koc.api.web.InternalProfileController;
import com.influencer.koc.core.application.port.out.KocProfileRepositoryPort;
import com.influencer.koc.core.application.port.out.KycGatewayPort;
import com.influencer.koc.core.application.port.out.SocialAccountRepositoryPort;
import com.influencer.koc.core.domain.model.KocProfile;
import com.influencer.koc.core.domain.model.PlatformType;
import com.influencer.koc.core.domain.model.SocialAccount;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class KycInvitationGateTest {
    @Test
    void eligibilityRequiresBothCurrentKycAndVerifiedSocialAccount() {
        var profiles = mock(KocProfileRepositoryPort.class);
        var social = mock(SocialAccountRepositoryPort.class);
        var kyc = mock(KycGatewayPort.class);
        var now = Instant.now();
        var profile = KocProfile.create(UUID.randomUUID(), "KOC000001", "Test", "bio",
                "Beauty", "HCM", BigDecimal.TEN, null, null, now);
        var account = SocialAccount.create(profile.getId(), PlatformType.TIKTOK, "test", now);
        when(profiles.findById(profile.getId())).thenReturn(Optional.of(profile));
        when(social.findByKocId(profile.getId())).thenReturn(List.of(account));
        var controller = new InternalProfileController(profiles, null, social, kyc, null, "test-secret");

        when(kyc.getRecord(profile.getId())).thenReturn(Optional.empty());
        assertThat(controller.eligibility(profile.getId(), "test-secret")).containsEntry("eligibleForInvitation", false);

        when(kyc.getRecord(profile.getId())).thenReturn(Optional.of(new KycGatewayPort.KycRecord("APPROVED", null, null)));
        assertThat(controller.eligibility(profile.getId(), "test-secret")).containsEntry("eligibleForInvitation", false);
        account.markVerified(now);
        assertThat(controller.eligibility(profile.getId(), "test-secret")).containsEntry("eligibleForInvitation", true);

        for (String status : List.of("NOT_STARTED", "IN_PROGRESS", "IN_REVIEW", "DECLINED", "SANDBOX_APPROVED")) {
            when(kyc.getRecord(profile.getId())).thenReturn(Optional.of(new KycGatewayPort.KycRecord(status, null, null)));
            assertThat(controller.eligibility(profile.getId(), "test-secret"))
                    .as("KYC state %s must not grant invitations", status)
                    .containsEntry("eligibleForInvitation", false);
        }

        when(kyc.getRecord(profile.getId())).thenReturn(Optional.of(new KycGatewayPort.KycRecord("EXPIRED", null, null)));
        assertThat(controller.eligibility(profile.getId(), "test-secret")).containsEntry("eligibleForInvitation", false);
        when(kyc.getRecord(profile.getId())).thenThrow(new IllegalStateException("unavailable"));
        assertThatThrownBy(() -> controller.eligibility(profile.getId(), "test-secret"))
                .isInstanceOf(IllegalStateException.class);
    }
}
