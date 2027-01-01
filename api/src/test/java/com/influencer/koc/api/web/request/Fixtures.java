package com.influencer.koc.api.web.request;

import com.influencer.koc.core.domain.model.KocProfile;
import com.influencer.koc.core.domain.model.PayoutAccount;
import com.influencer.koc.core.domain.model.PlatformType;
import com.influencer.koc.core.domain.model.SocialAccount;
import com.influencer.koc.core.domain.model.SocialPlatform;
import com.influencer.koc.core.domain.model.TaxProfile;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Dữ liệu domain giả, chỉ dùng trong test. */
final class Fixtures {
    static final Instant T = Instant.parse("2027-01-01T00:00:00Z");

    private Fixtures() {
    }

    static KocProfile profile(UUID id, UUID userId) {
        return KocProfile.restore(id, userId, "KOC-TEST1", "Nguyen Van A", "bio", "beauty", "HCM",
                new BigDecimal("1000000"), "{}", new BigDecimal("2.50"), "https://cdn.test/a.png", T, T);
    }

    static KocProfile profile(UUID userId) {
        return profile(UUID.randomUUID(), userId);
    }

    static SocialAccount account(UUID id, UUID kocId, PlatformType platform) {
        return SocialAccount.restore(id, kocId, platform, "handle_test", 1000, new BigDecimal("3.50"),
                SocialAccount.Source.SELF_REPORTED, null, null, null, null, T, T);
    }

    static SocialPlatform platform(PlatformType type, boolean enabled) {
        return SocialPlatform.restore(type, type.name(), enabled, true, T, T);
    }

    static TaxProfile tax(UUID kocId, String idNumber) {
        return TaxProfile.restore(UUID.randomUUID(), kocId, "0312345678", idNumber, true);
    }

    static PayoutAccount payout(UUID kocId) {
        return PayoutAccount.restore(UUID.randomUUID(), kocId, "970436", "0123456789", "NGUYEN VAN A");
    }
}
