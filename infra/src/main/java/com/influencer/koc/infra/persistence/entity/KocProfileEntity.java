package com.influencer.koc.infra.persistence.entity;

import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;
import jakarta.persistence.EntityListeners;
import com.influencer.koc.core.domain.model.KocProfile;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

/**
 * JPA entity khớp bảng có sẵn {@code koc_profiles}
 * (timestamp = timestamp without time zone nên dùng LocalDateTime).
 * KYC status + document hash đã tách sang kyc-service (kyc_db) — bảng này chỉ còn hồ sơ.
 */
@Entity
@Table(name = "koc_profiles",
        uniqueConstraints = @UniqueConstraint(name = "uk_koc_profiles_user_id", columnNames = "user_id"))
@EntityListeners(AuditingEntityListener.class)
public class KocProfileEntity {

    // ----- 4 cột audit (Spring Data JPA auditing, JpaAuditingConfig) -----
    @CreatedBy
    @Column(name = "created_by", updatable = false)
    private UUID createdBy;
    @LastModifiedBy
    @Column(name = "updated_by")
    private UUID updatedBy;


    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "code", nullable = false, unique = true)
    private String code;

    @Column(name = "full_name", nullable = false)
    private String fullName;

    @Column(name = "bio")
    private String bio;

    @Column(name = "category")
    private String category;

    @Column(name = "location")
    private String location;

    @Column(name = "base_rate")
    private BigDecimal baseRate;

    @Column(name = "demographics")
    private String demographics;

    @Column(name = "reputation_score")
    private BigDecimal reputationScore;

    @Column(name = "avatar_url")
    private String avatarUrl;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    protected KocProfileEntity() {
    }

    public static KocProfileEntity from(KocProfile profile) {
        KocProfileEntity entity = new KocProfileEntity();
        entity.id = profile.getId();
        entity.userId = profile.getUserId();
        entity.code = profile.getCode();
        entity.fullName = profile.getFullName();
        entity.bio = profile.getBio();
        entity.category = profile.getCategory();
        entity.location = profile.getLocation();
        entity.baseRate = profile.getBaseRate();
        entity.demographics = profile.getDemographics();
        entity.reputationScore = profile.getReputationScore();
        entity.avatarUrl = profile.getAvatarUrl();
        entity.createdAt = toLocal(profile.getCreatedAt());
        entity.updatedAt = toLocal(profile.getUpdatedAt());
        return entity;
    }

    /** Cập nhật entity đã nạp từ DB (giữ nguyên id/createdAt). */
    public void apply(KocProfile profile) {
        this.fullName = profile.getFullName();
        this.bio = profile.getBio();
        this.category = profile.getCategory();
        this.location = profile.getLocation();
        this.baseRate = profile.getBaseRate();
        this.demographics = profile.getDemographics();
        this.reputationScore = profile.getReputationScore();
        this.avatarUrl = profile.getAvatarUrl();
        this.updatedAt = toLocal(profile.getUpdatedAt());
    }

    public KocProfile toDomain() {
        return KocProfile.restore(id, userId, code, fullName, bio, category, location,
                baseRate, demographics, reputationScore, avatarUrl,
                createdAt.toInstant(ZoneOffset.UTC), updatedAt.toInstant(ZoneOffset.UTC));
    }

    private static LocalDateTime toLocal(java.time.Instant instant) {
        return LocalDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    public UUID getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
