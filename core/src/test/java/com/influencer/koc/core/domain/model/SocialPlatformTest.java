package com.influencer.koc.core.domain.model;

import com.influencer.koc.core.domain.exception.BadRequestException;
import org.junit.jupiter.api.Test;
import java.time.Instant;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SocialPlatformTest {
    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

    @Test void partialUpdate_keepsUnspecifiedFieldsAndCode() {
        SocialPlatform platform = SocialPlatform.restore(PlatformType.TIKTOK, "TikTok", true, true, NOW, NOW);
        platform.update("TikTok Shop", null, false, NOW.plusSeconds(1));
        assertThat(platform.getCode()).isEqualTo(PlatformType.TIKTOK);
        assertThat(platform.getDisplayName()).isEqualTo("TikTok Shop");
        assertThat(platform.isEnabled()).isTrue();
        assertThat(platform.isVerificationSupported()).isFalse();
    }

    @Test void emptyUpdate_isRejected() {
        SocialPlatform platform = SocialPlatform.restore(PlatformType.TIKTOK, "TikTok", true, true, NOW, NOW);
        assertThatThrownBy(() -> platform.update(null, null, null, NOW))
                .isInstanceOf(BadRequestException.class);
    }
}
