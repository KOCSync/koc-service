package com.influencer.koc.api.web.dto;

import com.influencer.koc.core.domain.model.SocialAccount;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Hồ sơ KOC trả về client — gồm socialAccounts + kycStatus (aggregate từ
 * kyc-service; String để JSON contract giữ nguyên "APPROVED"/"NOT_STARTED"/...).
 *
 * <p>avatarUrl là dữ liệu riêng tư của KOC: chủ hồ sơ + ADMIN thấy,
 * BUSINESS chỉ thấy bản {@link #stripSensitive()} (xem hồ sơ/search).</p>
 */
public record KocProfileResponse(
        UUID id,
        UUID userId,
        String code,
        String fullName,
        String bio,
        String category,
        String location,
        BigDecimal baseRate,
        String demographics,
        BigDecimal reputationScore,
        String avatarUrl,
        String kycStatus,
        boolean eligibleForInvitation,
        Instant createdAt,
        Instant updatedAt,
        List<SocialAccountResponse> socialAccounts) {

    public static KocProfileResponse of(com.influencer.koc.core.domain.model.KocProfile profile,
                                        List<SocialAccount> socialAccounts,
                                        String kycStatus) {
        return new KocProfileResponse(
                profile.getId(), profile.getUserId(), profile.getCode(), profile.getFullName(), profile.getBio(),
                profile.getCategory(), profile.getLocation(), profile.getBaseRate(),
                profile.getDemographics(), profile.getReputationScore(),
                profile.getAvatarUrl(),
                kycStatus,
                "APPROVED".equals(kycStatus)
                        && profile.isEligibleForInvitation(socialAccounts == null ? List.of() : socialAccounts),
                profile.getCreatedAt(), profile.getUpdatedAt(),
                socialAccounts == null ? List.of()
                        : socialAccounts.stream().map(SocialAccountResponse::of).toList());
    }

    /** Bản copy không avatar — dùng cho caller không phải chủ hồ sơ (BUSINESS). */
    public KocProfileResponse stripSensitive() {
        if (avatarUrl == null) {
            return this;
        }
        return new KocProfileResponse(id, userId, code, fullName, bio, category, location, baseRate,
                demographics, reputationScore, null, kycStatus, eligibleForInvitation,
                createdAt, updatedAt, socialAccounts);
    }
}
