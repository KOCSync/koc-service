package com.influencer.koc.api.web.dto;
import com.influencer.koc.core.domain.model.SocialPlatform;
import java.time.Instant;
public record SocialPlatformResponse(String code, String displayName, boolean enabled,
                                     boolean verificationSupported, Instant createdAt, Instant updatedAt) {
    public static SocialPlatformResponse from(SocialPlatform p) {
        return new SocialPlatformResponse(p.getCode().name(), p.getDisplayName(), p.isEnabled(),
                p.isVerificationSupported(), p.getCreatedAt(), p.getUpdatedAt());
    }
}
