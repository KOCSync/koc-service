package com.influencer.koc.core.application.port.out;

import com.influencer.koc.core.domain.model.PlatformType;
import com.influencer.koc.core.domain.model.SocialPlatform;

import java.util.List;
import java.util.Optional;

public interface SocialPlatformRepositoryPort {
    List<SocialPlatform> findAll();
    Optional<SocialPlatform> findByCode(PlatformType code);
    SocialPlatform save(SocialPlatform platform);
}
