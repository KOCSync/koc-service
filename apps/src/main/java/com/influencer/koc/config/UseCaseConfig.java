package com.influencer.koc.config;

import com.influencer.koc.core.application.port.out.KocProfileRepositoryPort;
import com.influencer.koc.core.application.port.out.SocialAccountRepositoryPort;
import com.influencer.koc.core.application.service.KocProfileManagementService;
import com.influencer.koc.core.application.service.KocProfileQueryService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/**
 * Wiring cho application layer — service trong core không phụ thuộc Spring,
 * nên được khai báo bean ở đây (khớp cách làm của identity/business hexagonal).
 */
@Configuration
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
}
