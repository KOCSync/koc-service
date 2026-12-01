package com.influencer.koc.core.domain.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Hồ sơ cá nhân KOC — nơi duy nhất lưu thông tin nhạy cảm nên tách riêng
 * để dễ áp NFR Data Privacy. Chủ tài khoản tự nhập/sửa (FR-00).
 * KYC status + CCCD hash không nằm đây — đã tách sang kyc-service.
 *
 * <p>Không annotation JPA/Lombok — persistence adapter (infra) giữ entity riêng.</p>
 */
public class KocProfile {

    private final UUID id;
    private final UUID userId;
    private final String code;
    private String fullName;
    private String bio;
    private String category;
    private String location;
    private BigDecimal baseRate;
    private String demographics;
    private BigDecimal reputationScore;
    private String avatarUrl;
    private final Instant createdAt;
    private Instant updatedAt;

    private KocProfile(UUID id, UUID userId, String code, String fullName, String bio, String category,
                       String location, BigDecimal baseRate, String demographics,
                       BigDecimal reputationScore, String avatarUrl,
                       Instant createdAt, Instant updatedAt) {
        this.id = Objects.requireNonNull(id, "id");
        this.userId = Objects.requireNonNull(userId, "userId");
        this.code = Objects.requireNonNull(code, "code");
        this.fullName = Objects.requireNonNull(fullName, "fullName");
        this.bio = bio;
        this.category = category;
        this.location = location;
        this.baseRate = baseRate;
        this.demographics = demographics;
        this.reputationScore = reputationScore;
        this.avatarUrl = avatarUrl;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt");
    }

    public static KocProfile create(UUID userId, String code, String fullName, String bio, String category,
                                    String location, BigDecimal baseRate, String demographics,
                                    String avatarUrl, Instant now) {
        Objects.requireNonNull(now, "now");
        return new KocProfile(UUID.randomUUID(), userId, code, fullName, bio, category, location,
                baseRate, demographics, BigDecimal.ZERO, avatarUrl, now, now);
    }

    /** Dựng lại từ persistence — không sinh id/timestamp mới. */
    public static KocProfile restore(UUID id, UUID userId, String code, String fullName, String bio, String category,
                                     String location, BigDecimal baseRate, String demographics,
                                     BigDecimal reputationScore, String avatarUrl,
                                     Instant createdAt, Instant updatedAt) {
        return new KocProfile(id, userId, code, fullName, bio, category, location, baseRate,
                demographics, reputationScore, avatarUrl, createdAt, updatedAt);
    }

    /**
     * Patch: field null/blank = giữ nguyên (khớp semantics của service cũ).
     * Chỉ chạm updatedAt khi có thay đổi thật.
     */
    public void applyPatch(String fullName, String bio, String category, String location,
                           BigDecimal baseRate, String demographics, String avatarUrl, Instant now) {
        Objects.requireNonNull(now, "now");
        boolean changed = false;

        if (fullName != null && !fullName.isBlank()) {
            this.fullName = fullName;
            changed = true;
        }
        if (bio != null && !bio.isBlank()) {
            this.bio = bio;
            changed = true;
        }
        if (category != null && !category.isBlank()) {
            this.category = category;
            changed = true;
        }
        if (location != null && !location.isBlank()) {
            this.location = location;
            changed = true;
        }
        if (baseRate != null) {
            this.baseRate = baseRate;
            changed = true;
        }
        if (demographics != null && !demographics.isBlank()) {
            this.demographics = demographics;
            changed = true;
        }
        if (avatarUrl != null && !avatarUrl.isBlank()) {
            this.avatarUrl = avatarUrl.trim();
            changed = true;
        }
        if (changed) {
            this.updatedAt = now;
        }
    }

    /**
     * BR-0.1: hồ sơ cá nhân "hoàn thiện" = có bio + category + location + baseRate
     * (fullName luôn có khi tạo hồ sơ).
     */
    public boolean isProfileCompleted() {
        return bio != null && !bio.isBlank()
                && category != null && !category.isBlank()
                && location != null && !location.isBlank()
                && baseRate != null;
    }

    /**
     * Chống gian lận — cập nhật reputation từ kết quả final-verify post của
     * content-service (internal call).
     * Scale 0.00..5.00:
     * <ul>
     *   <li>pass: điểm mới = trung bình của điểm cũ và tín hiệu
     *       {@code engagementRate/2} (engagement 10% → 5 điểm tối đa)</li>
     *   <li>fail (bài xoá / keyword sai / R9): trừ 0.5, tối thiểu 0</li>
     * </ul>
     */
    public void acceptReputationSignal(java.math.BigDecimal engagementRate, boolean passed,
                                       Instant now) {
        Objects.requireNonNull(now, "now");
        java.math.BigDecimal signal;
        if (passed) {
            if (engagementRate == null || engagementRate.signum() < 0) {
                signal = java.math.BigDecimal.ONE;
            } else {
                signal = engagementRate.divide(java.math.BigDecimal.TWO, 2,
                        java.math.RoundingMode.HALF_UP);
            }
            java.math.BigDecimal merged = reputationScore
                    .add(signal.min(java.math.BigDecimal.valueOf(5)))
                    .divide(java.math.BigDecimal.TWO, 2, java.math.RoundingMode.HALF_UP)
                    .min(java.math.BigDecimal.valueOf(5));
            reputationScore = merged;
        } else {
            reputationScore = reputationScore
                    .subtract(java.math.BigDecimal.valueOf(0.5))
                    .max(java.math.BigDecimal.ZERO);
        }
        updatedAt = now;
    }

    public boolean isEligibleForInvitation(List<SocialAccount> socialAccounts) {
        return isProfileCompleted() && socialAccounts.stream()
                .anyMatch(account -> account.getKocId().equals(id)
                        && account.getVerifiedAt() != null && !account.isNeedsReauth());
    }

    public UUID getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    public String getCode() {
        return code;
    }

    public String getFullName() {
        return fullName;
    }

    public String getBio() {
        return bio;
    }

    public String getCategory() {
        return category;
    }

    public String getLocation() {
        return location;
    }

    public BigDecimal getBaseRate() {
        return baseRate;
    }

    public String getDemographics() {
        return demographics;
    }

    public BigDecimal getReputationScore() {
        return reputationScore;
    }

    public String getAvatarUrl() {
        return avatarUrl;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
