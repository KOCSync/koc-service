package com.influencer.koc.infra.persistence.entity;

import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;
import jakarta.persistence.EntityListeners;
import com.influencer.koc.core.domain.model.PlatformType;
import com.influencer.koc.core.domain.model.SocialAccount;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

/**
 * JPA entity khớp bảng có sẵn {@code social_accounts}
 * (không có FK constraint trong DB — adapter tự cascade khi xóa hồ sơ KOC).
 */
@Entity
@Table(name = "social_accounts")
@EntityListeners(AuditingEntityListener.class)
public class SocialAccountEntity {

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

    @Column(name = "koc_id", nullable = false)
    private UUID kocId;

    @Enumerated(EnumType.STRING)
    @Column(name = "platform", nullable = false)
    private PlatformType platform;

    @Column(name = "handle", nullable = false)
    private String handle;

    @Column(name = "followers_count")
    private Integer followersCount;

    @Column(name = "engagement_rate")
    private BigDecimal engagementRate;

    @Enumerated(EnumType.STRING)
    @Column(name = "source")
    private SocialAccount.Source source;

    @Column(name = "verified_at")
    private LocalDateTime verifiedAt;

    // A4 — token OAuth đã mã hóa AES (không bao giờ plaintext trong DB).
    @Column(name = "oauth_token_encrypted")
    private String oauthTokenEncrypted;

    @Column(name = "oauth_refresh_encrypted")
    private String oauthRefreshEncrypted;

    @Column(name = "oauth_token_expires_at")
    private LocalDateTime oauthTokenExpiresAt;

    @Column(name = "open_id")
    private String openId;
    @Column(name = "union_id")
    private String unionId;
    @Column(name = "avatar_url", columnDefinition = "text")
    private String avatarUrl;
    @Column(name = "display_name")
    private String displayName;
    @Column(name = "following_count")
    private Long followingCount;
    @Column(name = "likes_count")
    private Long likesCount;
    @Column(name = "video_count")
    private Long videoCount;
    @Column(name = "stats_fetched_at")
    private LocalDateTime statsFetchedAt;
    @Column(name = "needs_reauth", nullable = false)
    private boolean needsReauth;
    @Column(name = "oauth_granted_scopes", length = 2048)
    private String oauthGrantedScopes;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    protected SocialAccountEntity() {
    }

    public static SocialAccountEntity from(SocialAccount account) {
        SocialAccountEntity entity = new SocialAccountEntity();
        entity.id = account.getId();
        entity.kocId = account.getKocId();
        entity.platform = account.getPlatform();
        entity.handle = account.getHandle();
        entity.followersCount = account.getFollowersCount();
        entity.engagementRate = account.getEngagementRate();
        entity.source = account.getSource();
        entity.verifiedAt = toLocal(account.getVerifiedAt());
        entity.oauthTokenEncrypted = account.getOauthTokenEncrypted();
        entity.oauthRefreshEncrypted = account.getOauthRefreshEncrypted();
        entity.oauthTokenExpiresAt = toLocal(account.getOauthTokenExpiresAt());
        entity.openId = account.getOpenId();
        entity.unionId = account.getUnionId();
        entity.avatarUrl = account.getAvatarUrl();
        entity.displayName = account.getDisplayName();
        entity.followingCount = account.getFollowingCount();
        entity.likesCount = account.getLikesCount();
        entity.videoCount = account.getVideoCount();
        entity.statsFetchedAt = toLocal(account.getStatsFetchedAt());
        entity.needsReauth = account.isNeedsReauth();
        entity.oauthGrantedScopes = account.getOauthGrantedScopes();
        entity.createdAt = toLocal(account.getCreatedAt());
        entity.updatedAt = toLocal(account.getUpdatedAt());
        return entity;
    }

    /** Cập nhật entity đã nạp từ DB (giữ nguyên id/createdAt). */
    public void apply(SocialAccount account) {
        this.handle = account.getHandle();
        this.followersCount = account.getFollowersCount();
        this.engagementRate = account.getEngagementRate();
        this.source = account.getSource();
        this.verifiedAt = toLocal(account.getVerifiedAt());
        this.oauthTokenEncrypted = account.getOauthTokenEncrypted();
        this.oauthRefreshEncrypted = account.getOauthRefreshEncrypted();
        this.oauthTokenExpiresAt = toLocal(account.getOauthTokenExpiresAt());
        this.openId = account.getOpenId();
        this.unionId = account.getUnionId();
        this.avatarUrl = account.getAvatarUrl();
        this.displayName = account.getDisplayName();
        this.followingCount = account.getFollowingCount();
        this.likesCount = account.getLikesCount();
        this.videoCount = account.getVideoCount();
        this.statsFetchedAt = toLocal(account.getStatsFetchedAt());
        this.needsReauth = account.isNeedsReauth();
        this.oauthGrantedScopes = account.getOauthGrantedScopes();
        this.updatedAt = toLocal(account.getUpdatedAt());
    }

    public SocialAccount toDomain() {
        SocialAccount account = SocialAccount.restore(id, kocId, platform, handle, followersCount, engagementRate,
                source,
                verifiedAt == null ? null : verifiedAt.toInstant(ZoneOffset.UTC),
                oauthTokenEncrypted, oauthRefreshEncrypted,
                oauthTokenExpiresAt == null ? null : oauthTokenExpiresAt.toInstant(ZoneOffset.UTC),
                createdAt.toInstant(ZoneOffset.UTC), updatedAt.toInstant(ZoneOffset.UTC));
        account.setPlatformIdentity(openId, unionId, avatarUrl, displayName);
        account.setPlatformStats(followingCount, likesCount, videoCount,
                statsFetchedAt == null ? null : statsFetchedAt.toInstant(ZoneOffset.UTC));
        account.setNeedsReauth(needsReauth);
        account.storeGrantedScopes(oauthGrantedScopes);
        return account;
    }

    private static LocalDateTime toLocal(java.time.Instant instant) {
        return instant == null ? null : LocalDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    public UUID getId() {
        return id;
    }

    public UUID getKocId() {
        return kocId;
    }
}
