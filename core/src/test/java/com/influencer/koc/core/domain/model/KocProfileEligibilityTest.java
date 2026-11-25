package com.influencer.koc.core.domain.model;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** KOC đủ điều kiện nhận lời mời = hồ sơ hoàn thiện + >= 1 tài khoản MXH đã xác minh. */
class KocProfileEligibilityTest {

    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

    private static KocProfile profile(String bio, String category, String location, BigDecimal baseRate) {
        return KocProfile.create(UUID.randomUUID(), "KOC000001", "Nguyen Van A", bio, category, location,
                baseRate, null, null, NOW);
    }

    private static SocialAccount account(UUID kocId, Instant verifiedAt) {
        SocialAccount account = SocialAccount.create(kocId, PlatformType.TIKTOK, "handle", NOW);
        if (verifiedAt != null) {
            account.markVerified(verifiedAt);
        }
        return account;
    }

    @Test
    void duDieuKien_khi_hoSoDayDu_va_co_accountDaXacMinh() {
        KocProfile koc = profile("bio", "Beauty", "HCM", BigDecimal.TEN);

        assertThat(koc.isEligibleForInvitation(
                List.of(account(koc.getId(), NOW)))).isTrue();
    }

    @Test
    void khongDuDieuKien_khi_chuaCoAccountNao() {
        KocProfile koc = profile("bio", "Beauty", "HCM", BigDecimal.TEN);

        assertThat(koc.isEligibleForInvitation(List.of())).isFalse();
    }

    @Test
    void khongDuDieuKien_khi_accountChuaXacMinh() {
        KocProfile koc = profile("bio", "Beauty", "HCM", BigDecimal.TEN);

        assertThat(koc.isEligibleForInvitation(
                List.of(account(koc.getId(), null)))).isFalse();
    }

    @Test
    void chiCanMotAccountDaXacMinh_la_du() {
        KocProfile koc = profile("bio", "Beauty", "HCM", BigDecimal.TEN);

        assertThat(koc.isEligibleForInvitation(List.of(
                account(koc.getId(), null),
                account(koc.getId(), NOW)))).isTrue();
    }

    @Test
    void khongDuDieuKien_khi_hoSoThieu() {
        KocProfile thieuBaseRate = profile("bio", "Beauty", "HCM", null);
        List<SocialAccount> verified = List.of(account(thieuBaseRate.getId(), NOW));

        assertThat(thieuBaseRate.isEligibleForInvitation(verified)).isFalse();
    }
}
