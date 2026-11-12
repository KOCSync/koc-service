package com.influencer.koc.core.application.port.in;

import com.influencer.koc.core.domain.model.PlatformType;
import com.influencer.koc.core.domain.model.SocialPlatform;

import java.util.List;
import java.util.UUID;

public interface ManageSocialPlatformUseCase {
    List<SocialPlatform> list();
    SocialPlatform update(PlatformType code, UpdateCommand command, UUID actorId);

    record UpdateCommand(String displayName, Boolean enabled, Boolean verificationSupported) {}
}
