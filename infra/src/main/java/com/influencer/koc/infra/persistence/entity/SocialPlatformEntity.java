package com.influencer.koc.infra.persistence.entity;

import com.influencer.koc.core.domain.model.PlatformType;
import com.influencer.koc.core.domain.model.SocialPlatform;
import jakarta.persistence.*;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

@Entity
@Table(name = "social_platforms")
public class SocialPlatformEntity {
    @Id @Enumerated(EnumType.STRING) @Column(name = "code", length = 32) private PlatformType code;
    @Column(name = "display_name", nullable = false, length = 100) private String displayName;
    @Column(name = "enabled", nullable = false) private boolean enabled;
    @Column(name = "verification_supported", nullable = false) private boolean verificationSupported;
    @Column(name = "created_at", nullable = false) private LocalDateTime createdAt;
    @Column(name = "updated_at", nullable = false) private LocalDateTime updatedAt;
    protected SocialPlatformEntity() {}
    public static SocialPlatformEntity from(SocialPlatform platform) {
        SocialPlatformEntity entity = new SocialPlatformEntity();
        entity.apply(platform);
        return entity;
    }
    public void apply(SocialPlatform p) {
        code=p.getCode(); displayName=p.getDisplayName(); enabled=p.isEnabled();
        verificationSupported=p.isVerificationSupported();
        createdAt=LocalDateTime.ofInstant(p.getCreatedAt(), ZoneOffset.UTC);
        updatedAt=LocalDateTime.ofInstant(p.getUpdatedAt(), ZoneOffset.UTC);
    }
    public SocialPlatform toDomain() { return SocialPlatform.restore(code, displayName, enabled,
            verificationSupported, createdAt.toInstant(ZoneOffset.UTC), updatedAt.toInstant(ZoneOffset.UTC)); }
}
