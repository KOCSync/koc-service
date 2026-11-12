package com.influencer.koc.core.application.service;

import com.influencer.koc.core.application.port.in.ManageSocialPlatformUseCase;
import com.influencer.koc.core.application.port.out.KocAuditLogPort;
import com.influencer.koc.core.application.port.out.SocialPlatformRepositoryPort;
import com.influencer.koc.core.domain.exception.BadRequestException;
import com.influencer.koc.core.domain.model.KocAuditEventType;
import com.influencer.koc.core.domain.model.KocAuditLog;
import com.influencer.koc.core.domain.model.PlatformType;
import com.influencer.koc.core.domain.model.SocialPlatform;

import java.time.Clock;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

public class SocialPlatformService implements ManageSocialPlatformUseCase {
    private final SocialPlatformRepositoryPort platforms;
    private final KocAuditLogPort auditLog;
    private final Clock clock;

    public SocialPlatformService(SocialPlatformRepositoryPort platforms, KocAuditLogPort auditLog, Clock clock) {
        this.platforms = Objects.requireNonNull(platforms, "platforms");
        this.auditLog = Objects.requireNonNull(auditLog, "auditLog");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    @Override public List<SocialPlatform> list() {
        return platforms.findAll().stream().sorted(Comparator.comparing(p -> p.getCode().name())).toList();
    }

    @Override public SocialPlatform update(PlatformType code, UpdateCommand command, UUID actorId) {
        if (command == null) throw new BadRequestException("Request body là bắt buộc");
        SocialPlatform platform = platforms.findByCode(code)
                .orElseThrow(() -> new BadRequestException("Platform không tồn tại: " + code));
        String beforeDisplayName = platform.getDisplayName();
        boolean beforeEnabled = platform.isEnabled();
        boolean beforeVerificationSupported = platform.isVerificationSupported();
        platform.update(command.displayName(), command.enabled(), command.verificationSupported(), clock.instant());
        SocialPlatform saved = platforms.save(platform);
        auditLog.append(KocAuditLog.append(null, KocAuditLog.ENTITY_SOCIAL_PLATFORM, null,
                KocAuditEventType.SOCIAL_PLATFORM_UPDATED, null, null, actorId,
                KocAuditLog.json("code", code,
                        "beforeDisplayName", beforeDisplayName, "beforeEnabled", beforeEnabled,
                        "beforeVerificationSupported", beforeVerificationSupported,
                        "afterDisplayName", saved.getDisplayName(), "afterEnabled", saved.isEnabled(),
                        "afterVerificationSupported", saved.isVerificationSupported()), clock.instant()));
        return saved;
    }
}
