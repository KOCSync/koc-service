package com.influencer.koc.core.application.service;

import com.influencer.koc.core.application.port.out.TikTokPostingPort.CreatorInfo;
import com.influencer.koc.core.application.port.out.TikTokPostingPort.PostSettings;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.assertj.core.api.Assertions.*;

class TikTokPostingPolicyTest {
    private final CreatorInfo creator = new CreatorInfo("name", "Name", null,
            List.of("PUBLIC_TO_EVERYONE", "SELF_ONLY"), false, true, false, 60);

    @Test
    void acceptsExplicitChoicesAndConsent() {
        var settings = new PostSettings("caption", "PUBLIC_TO_EVERYONE", true, false, false,
                true, false, true, true, false);
        assertThatCode(() -> TikTokPostingPolicy.validate(creator, settings, false, 50)).doesNotThrowAnyException();
    }

    @Test
    void rejectsMissingConsentAndDisabledInteractions() {
        var noConsent = new PostSettings("", "SELF_ONLY", false, false, false, false, false, false, false, false);
        var duet = new PostSettings("", "PUBLIC_TO_EVERYONE", false, true, false, false, false, false, true, false);
        assertThatThrownBy(() -> TikTokPostingPolicy.validate(creator, noConsent, false, 10));
        assertThatThrownBy(() -> TikTokPostingPolicy.validate(creator, duet, false, 10));
    }

    @Test
    void rejectsPrivateBrandedContentAndExcessiveDuration() {
        var privateBrand = new PostSettings("", "SELF_ONLY", false, false, false, true, false, true, true, false);
        var normal = new PostSettings("", "PUBLIC_TO_EVERYONE", false, false, false, false, false, false, true, false);
        assertThatThrownBy(() -> TikTokPostingPolicy.validate(creator, privateBrand, false, 10));
        assertThatThrownBy(() -> TikTokPostingPolicy.validate(creator, normal, false, 61));
    }
}
