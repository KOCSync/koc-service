package com.influencer.koc.core.domain.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Tài khoản MXH của KOC (tiktok/facebook/youtube) — FR theo CoreFlows.
 * <p>
 * A1 fix: followers_count / engagement_rate chỉ được ghi qua luồng OAuth
 * (source = OAUTH_TIKTOK). KOC không tự khai được — create/applyPatch bỏ 2 field này.
 */
public class SocialAccount {

    /** Nguồn dữ liệu — fix rủi ro A1 (follower/engagement tự khai không xác minh). */
    public enum Source {
        SELF_REPORTED,
        OAUTH_TIKTOK,
        OAUTH_FACEBOOK,
        OAUTH_INSTAGRAM,
        OAUTH_YOUTUBE;

        /** Platform → Source OAuth tương ứng — dùng cho cả OAuth + re-verify. */
        public static Source oauthSourceFor(PlatformType platform) {
            return switch (platform) {
                case TIKTOK -> OAUTH_TIKTOK;
                case FACEBOOK -> OAUTH_FACEBOOK;
                case INSTAGRAM -> OAUTH_INSTAGRAM;
                case YOUTUBE -> OAUTH_YOUTUBE;
                default -> throw new IllegalArgumentException(
                        "Platform chưa hỗ trợ OAuth: " + platform);
            };
        }
    }

    private final UUID id;
    private final UUID kocId;
    private final PlatformType platform;
    private String handle;
    private Integer followersCount;
    private BigDecimal engagementRate;
    private Source source;
    private Instant verifiedAt;
    // A4 — token OAuth LUÔN mã hóa (AES) trước khi lưu, không bao giờ plaintext.
    private String oauthTokenEncrypted;
    private String oauthRefreshEncrypted;
    private Instant oauthTokenExpiresAt;
    private String openId;
    private String unionId;
    private String avatarUrl;
    private String displayName;
    private Long followingCount;
    private Long likesCount;
    private Long videoCount;
    private Instant statsFetchedAt;
    private boolean needsReauth;
    private String oauthGrantedScopes;

    public String getOauthGrantedScopes() { return oauthGrantedScopes; }
    public void storeGrantedScopes(String scopes) {
        if (scopes != null) oauthGrantedScopes = scopes.trim();
    }
    public boolean hasScope(String scope) {
        return oauthGrantedScopes != null && java.util.Arrays.stream(oauthGrantedScopes.split("\\s+"))
                .anyMatch(scope::equals);
    }
    private final Instant createdAt;
    private Instant updatedAt;

    private SocialAccount(UUID id, UUID kocId, PlatformType platform, String handle,
                          Integer followersCount, BigDecimal engagementRate, Source source,
                          Instant verifiedAt, String oauthTokenEncrypted,
                          String oauthRefreshEncrypted, Instant oauthTokenExpiresAt,
                          Instant createdAt, Instant updatedAt) {
        this.id = Objects.requireNonNull(id, "id");
        this.kocId = Objects.requireNonNull(kocId, "kocId");
        this.platform = Objects.requireNonNull(platform, "platform");
        this.handle = Objects.requireNonNull(handle, "handle");
        this.followersCount = followersCount;
        this.engagementRate = engagementRate;
        this.source = source == null ? Source.SELF_REPORTED : source;
        this.verifiedAt = verifiedAt;
        this.oauthTokenEncrypted = oauthTokenEncrypted;
        this.oauthRefreshEncrypted = oauthRefreshEncrypted;
        this.oauthTokenExpiresAt = oauthTokenExpiresAt;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt");
    }

    /** KOC tạo — chỉ khai handle, KHÔNG khai followers/engagement (fix A1). */
    public static SocialAccount create(UUID kocId, PlatformType platform, String handle, Instant now) {
        Objects.requireNonNull(now, "now");
        return new SocialAccount(UUID.randomUUID(), kocId, platform, handle,
                null, null, Source.SELF_REPORTED, null, null, null, null, now, now);
    }

    /** Dựng lại từ persistence — không sinh id/timestamp mới. */
    public static SocialAccount restore(UUID id, UUID kocId, PlatformType platform, String handle,
                                        Integer followersCount, BigDecimal engagementRate,
                                        Source source, Instant verifiedAt,
                                        String oauthTokenEncrypted, String oauthRefreshEncrypted,
                                        Instant oauthTokenExpiresAt,
                                        Instant createdAt, Instant updatedAt) {
        return new SocialAccount(id, kocId, platform, handle, followersCount, engagementRate,
                source, verifiedAt, oauthTokenEncrypted, oauthRefreshEncrypted,
                oauthTokenExpiresAt, createdAt, updatedAt);
    }

    /**
     * Patch handle — follower/engagement chỉ ghi qua applyOAuthData (fix A1).
     */
    public void applyPatch(String handle, Instant now) {
        Objects.requireNonNull(now, "now");
        if (handle != null && !handle.isBlank()) {
            this.handle = handle;
            this.updatedAt = now;
        }
    }

    /** Ghi số liệu OAuth — source = OAUTH_TIKTOK, verifiedAt = now (fix A1). */
    public void applyOAuthData(String handle, Integer followersCount, BigDecimal engagementRate, Instant now) {
        applyOAuthData(Source.OAUTH_TIKTOK, handle, followersCount, engagementRate, now);
    }

    /**
     * Ghi số liệu OAuth theo platform — source = OAUTH_TIKTOK / OAUTH_FACEBOOK /
     * OAUTH_INSTAGRAM, verifiedAt = now (fix A1).
     */
    public void applyOAuthData(Source source, String handle, Integer followersCount,
                               BigDecimal engagementRate, Instant now) {
        Objects.requireNonNull(now, "now");
        Objects.requireNonNull(source, "source");
        if (handle != null && !handle.isBlank()) {
            this.handle = handle;
        }
        this.followersCount = followersCount;
        this.engagementRate = engagementRate;
        this.source = source;
        this.verifiedAt = now;
        this.updatedAt = now;
    }

    /** ADMIN verify thủ công — chỉ set verifiedAt (không thay số liệu). */
    public void markVerified(Instant now) {
        Objects.requireNonNull(now, "now");
        this.verifiedAt = now;
        this.updatedAt = now;
    }

    /**
     * Lưu token OAuth (đã mã hóa ở service) — phục vụ re-verify định kỳ (A4).
     *
     * @param tokenEncrypted   access token đã mã hóa (bắt buộc)
     * @param refreshEncrypted refresh token đã mã hóa — null = giữ refresh cũ
     * @param expiresAt        thời điểm access token hết hạn — null = không rõ
     */
    public void storeOAuthTokens(String tokenEncrypted, String refreshEncrypted,
                                 Instant expiresAt, Instant now) {
        Objects.requireNonNull(tokenEncrypted, "tokenEncrypted");
        Objects.requireNonNull(now, "now");
        this.oauthTokenEncrypted = tokenEncrypted;
        if (refreshEncrypted != null) {
            this.oauthRefreshEncrypted = refreshEncrypted;
        }
        this.oauthTokenExpiresAt = expiresAt;
        this.updatedAt = now;
    }

    public void setPlatformIdentity(String openId, String unionId, String avatarUrl, String displayName) {
        this.openId = openId;
        this.unionId = unionId;
        this.avatarUrl = avatarUrl;
        this.displayName = displayName;
    }

    public String getOpenId() { return openId; }
    public String getUnionId() { return unionId; }
    public String getAvatarUrl() { return avatarUrl; }
    public String getDisplayName() { return displayName; }
    public Long getFollowingCount() { return followingCount; }
    public Long getLikesCount() { return likesCount; }
    public Long getVideoCount() { return videoCount; }
    public Instant getStatsFetchedAt() { return statsFetchedAt; }
    public boolean isNeedsReauth() { return needsReauth; }
    public void setNeedsReauth(boolean needsReauth) { this.needsReauth = needsReauth; }

    public void setPlatformStats(Long followingCount, Long likesCount, Long videoCount, Instant fetchedAt) {
        this.followingCount = followingCount;
        this.likesCount = likesCount;
        this.videoCount = videoCount;
        this.statsFetchedAt = fetchedAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getKocId() {
        return kocId;
    }

    public PlatformType getPlatform() {
        return platform;
    }

    public String getHandle() {
        return handle;
    }

    public Integer getFollowersCount() {
        return followersCount;
    }

    public BigDecimal getEngagementRate() {
        return engagementRate;
    }

    public Source getSource() {
        return source;
    }

    public Instant getVerifiedAt() {
        return verifiedAt;
    }

    public String getOauthTokenEncrypted() {
        return oauthTokenEncrypted;
    }

    public String getOauthRefreshEncrypted() {
        return oauthRefreshEncrypted;
    }

    public Instant getOauthTokenExpiresAt() {
        return oauthTokenExpiresAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
