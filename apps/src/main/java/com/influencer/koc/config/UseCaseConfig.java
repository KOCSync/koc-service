package com.influencer.koc.config;

import com.influencer.koc.core.application.port.out.KocProfileRepositoryPort;
import com.influencer.koc.core.application.port.out.KycGatewayPort;
import com.influencer.koc.core.application.port.out.OAuthStateStorePort;
import com.influencer.koc.core.application.port.out.PendingFinalVerifyPort;
import com.influencer.koc.core.application.port.out.SocialAccountRepositoryPort;
import com.influencer.koc.core.application.port.out.TaxProfileRepositoryPort;
import com.influencer.koc.core.application.port.out.TikTokApiPort;
import com.influencer.koc.core.application.port.out.TokenCipherPort;
import com.influencer.koc.core.application.service.InvitationManagementService;
import com.influencer.koc.core.application.service.InvitationQueryService;
import com.influencer.koc.core.application.service.InvitationResponseService;
import com.influencer.koc.core.application.service.KocProfileManagementService;
import com.influencer.koc.core.application.service.KocProfileQueryService;
import com.influencer.koc.core.application.service.KycFacadeService;
import com.influencer.koc.core.application.service.ReverifyService;
import com.influencer.koc.core.application.service.SocialAccountManagementService;
import com.influencer.koc.core.application.service.SocialAccountQueryService;
import com.influencer.koc.core.application.service.SocialOAuthService;
import com.influencer.koc.core.application.service.TaxProfileManagementService;
import com.influencer.koc.core.application.service.TikTokVideoQueryService;
import com.influencer.koc.infra.social.SocialOAuthProperties;
import org.springframework.beans.factory.annotation.Value;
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
                                                                  PendingFinalVerifyPort pendingFinalVerify,
                                                                  Clock clock) {
        return new SocialAccountManagementService(repository, pendingFinalVerify, clock);
    }

    @Bean
    SocialAccountQueryService socialAccountQueryService(SocialAccountRepositoryPort repository) {
        return new SocialAccountQueryService(repository);
    }

    @Bean
    TaxProfileManagementService taxProfileManagementService(TaxProfileRepositoryPort repository,
                                                            KycGatewayPort kycGateway,
                                                            @Value("${app.kyc.document-hmac-key:}")
                                                            String documentHmacKey) {
        return new TaxProfileManagementService(repository, kycGateway, documentHmacKey);
    }

    @Bean
    KycFacadeService kycFacadeService(KocProfileRepositoryPort kocProfileRepository,
                                      KycGatewayPort kycGateway) {
        return new KycFacadeService(kocProfileRepository, kycGateway);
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

    /** OAuth TikTok — fix A1: follower/engagement chỉ ghi qua OAuth; token mã hóa (A4). */
    @Bean
    SocialOAuthService socialOAuthService(SocialAccountRepositoryPort accounts,
                                          OAuthStateStorePort stateStore,
                                          TikTokApiPort tikTokApi,
                                          TokenCipherPort tokenCipher,
                                          Clock clock) {
        return new SocialOAuthService(accounts, stateStore, tikTokApi, tokenCipher, clock);
    }

    /** Re-verify định kỳ chống follow ảo (fix A4). */
    @Bean
    ReverifyService reverifyService(SocialAccountRepositoryPort accounts,
                                    TikTokApiPort tikTokApi,
                                    TokenCipherPort tokenCipher,
                                    Clock clock) {
        return new ReverifyService(accounts, tikTokApi, tokenCipher, clock);
    }

    /** BIZ-5 — tra cứu video TikTok cho final-verify (content-service gọi qua internal API). */
    @Bean
    TikTokVideoQueryService tikTokVideoQueryService(SocialAccountRepositoryPort accounts,
                                                    TikTokApiPort tikTokApi,
                                                    TokenCipherPort tokenCipher,
                                                    Clock clock) {
        return new TikTokVideoQueryService(accounts, tikTokApi, tokenCipher, clock);
    }
}
