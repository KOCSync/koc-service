package com.influencer.koc.core.domain.model;

import com.influencer.koc.core.domain.exception.BadRequestException;

import java.time.Instant;
import java.util.Objects;

/** Runtime configuration for a stable {@link PlatformType} code. */
public final class SocialPlatform {
    private final PlatformType code;
    private String displayName;
    private boolean enabled;
    private boolean verificationSupported;
    private final Instant createdAt;
    private Instant updatedAt;

    private SocialPlatform(PlatformType code, String displayName, boolean enabled,
                           boolean verificationSupported, Instant createdAt, Instant updatedAt) {
        this.code = Objects.requireNonNull(code, "code");
        this.displayName = requireDisplayName(displayName);
        this.enabled = enabled;
        this.verificationSupported = verificationSupported;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt");
    }

    public static SocialPlatform restore(PlatformType code, String displayName, boolean enabled,
                                         boolean verificationSupported, Instant createdAt, Instant updatedAt) {
        return new SocialPlatform(code, displayName, enabled, verificationSupported, createdAt, updatedAt);
    }

    public void update(String displayName, Boolean enabled, Boolean verificationSupported, Instant now) {
        if (displayName == null && enabled == null && verificationSupported == null) {
            throw new BadRequestException("Phải cung cấp ít nhất một field để cập nhật platform");
        }
        if (displayName != null) this.displayName = requireDisplayName(displayName);
        if (enabled != null) this.enabled = enabled;
        if (verificationSupported != null) this.verificationSupported = verificationSupported;
        this.updatedAt = Objects.requireNonNull(now, "now");
    }

    private static String requireDisplayName(String value) {
        String normalized = value == null ? null : value.trim();
        if (normalized == null || normalized.isBlank()) {
            throw new BadRequestException("displayName không được để trống");
        }
        return normalized;
    }

    public PlatformType getCode() { return code; }
    public String getDisplayName() { return displayName; }
    public boolean isEnabled() { return enabled; }
    public boolean isVerificationSupported() { return verificationSupported; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
