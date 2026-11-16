package com.influencer.koc.infra.persistence.entity;

import java.util.UUID;
import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.CreatedBy;
import jakarta.persistence.Column;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;
import jakarta.persistence.EntityListeners;
import com.influencer.koc.core.domain.model.PlatformType;
import com.influencer.koc.core.domain.model.SocialPlatform;
import jakarta.persistence.*;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

@Entity
@Table(name = "social_platforms")
@EntityListeners(AuditingEntityListener.class)
public class SocialPlatformEntity {

    // ----- 4 cột audit (Spring Data JPA auditing, JpaAuditingConfig) -----
    @CreatedBy
    @Column(name = "created_by", updatable = false)
    private UUID createdBy;
    @LastModifiedBy
    @Column(name = "updated_by")
    private UUID updatedBy;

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
