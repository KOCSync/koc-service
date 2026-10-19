package com.influencer.koc.config;

import com.influencer.koc.core.application.port.out.KocProfileRepositoryPort;
import com.influencer.koc.core.application.port.out.SocialAccountRepositoryPort;
import com.influencer.koc.core.application.service.InvitationManagementService;
import com.influencer.koc.core.application.service.InvitationQueryService;
import com.influencer.koc.core.application.service.InvitationResponseService;
import com.influencer.koc.core.application.service.KocProfileManagementService;
import com.influencer.koc.core.application.service.KocProfileQueryService;
import com.influencer.koc.core.application.service.SocialAccountManagementService;
import com.influencer.koc.core.application.service.SocialAccountQueryService;
import com.influencer.koc.infra.social.SocialOAuthProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/**
 * Wiring cho application layer — service trong core không phụ thuộc Spring,
 * nên được khai báo bean ở đây (khớp cách làm của identity/business hexagonal).
 */
@Configuration
@EnableConfigurationProperties(SocialOAuthProperties.class)
public class UseCaseConfig {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    KocProfileManagementService kocProfileManagementService(KocProfileRepositoryPort repository,
                                                            Clock clock) {
        return new KocProfileManagementService(repository, clock);
    }

    @Bean
    KocProfileQueryService kocProfileQueryService(KocProfileRepositoryPort kocProfileRepository,
                                                  SocialAccountRepositoryPort socialAccountRepository) {
        return new KocProfileQueryService(kocProfileRepository, socialAccountRepository);
    }

    @Bean
    SocialAccountManagementService socialAccountManagementService(SocialAccountRepositoryPort repository,
                                                                  Clock clock) {
        return new SocialAccountManagementService(repository, clock);
    }

    @Bean
    SocialAccountQueryService socialAccountQueryService(SocialAccountRepositoryPort repository) {
        return new SocialAccountQueryService(repository);
    }

    /** MOCK invitation (invitation that thuoc campaign-service chua lam). */
    @Bean
    InvitationQueryService invitationQueryService(Clock clock,
                                                  KocProfileRepositoryPort kocProfiles) {
        return new InvitationQueryService(clock, kocProfiles);
    }

    @Bean
    InvitationResponseService invitationResponseService(InvitationQueryService invitations,
                                                        Clock clock) {
        return new InvitationResponseService(invitations, clock);
    }

    /** FR-06 — Business gửi / huỷ invitation (MOCK store). */
    @Bean
    InvitationManagementService invitationManagementService(InvitationQueryService invitations,
                                                            KocProfileRepositoryPort kocProfiles,
                                                            Clock clock) {
        return new InvitationManagementService(invitations, kocProfiles, clock);
    }
}
