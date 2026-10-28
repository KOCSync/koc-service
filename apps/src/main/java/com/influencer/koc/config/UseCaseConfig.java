package com.influencer.koc.config;

import com.influencer.koc.core.application.port.out.KocAuditLogPort;
import com.influencer.koc.core.application.port.out.KocProfileRepositoryPort;
import com.influencer.koc.core.application.port.out.KycGatewayPort;
import com.influencer.koc.core.application.port.out.OAuthStateStorePort;
import com.influencer.koc.core.application.port.out.PendingFinalVerifyPort;
import com.influencer.koc.core.application.port.out.SocialAccountRepositoryPort;
import com.influencer.koc.core.application.port.out.TaxProfileRepositoryPort;
import com.influencer.koc.core.application.port.out.PlatformApiPort;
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
import com.influencer.koc.core.application.service.SocialVideoQueryService;
import com.influencer.koc.core.application.service.TaxProfileManagementService;
import com.influencer.koc.core.domain.model.PlatformType;
import com.influencer.koc.infra.social.FacebookOAuthProperties;
import com.influencer.koc.infra.social.InstagramOAuthProperties;
import com.influencer.koc.infra.social.SocialOAuthProperties;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.util.List;
import java.util.Map;

/**
 * Wiring cho application layer — service trong core không phụ thuộc Spring,
 * nên được khai báo bean ở đây (khớp cách làm của identity/business hexagonal).
 */
@Configuration
@EnableConfigurationProperties({
        SocialOAuthProperties.class,
        FacebookOAuthProperties.class,
        InstagramOAuthProperties.class})
public class UseCaseConfig {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    KocProfileManagementService kocProfileManagementService(KocProfileRepositoryPort repository,
                                                            KocAuditLogPort auditLog,
                                                            Clock clock) {
        return new KocProfileManagementService(repository, auditLog, clock);
    }

    @Bean
    KocProfileQueryService kocProfileQueryService(KocProfileRepositoryPort kocProfileRepository,
                                                  SocialAccountRepositoryPort socialAccountRepository) {
        return new KocProfileQueryService(kocProfileRepository, socialAccountRepository);
    }

    @Bean
    SocialAccountManagementService socialAccountManagementService(SocialAccountRepositoryPort repository,
                                                                  PendingFinalVerifyPort pendingFinalVerify,
                                                                  KocAuditLogPort auditLog,
                                                                  Clock clock) {
        return new SocialAccountManagementService(repository, pendingFinalVerify, auditLog, clock);
    }

    @Bean
    SocialAccountQueryService socialAccountQueryService(SocialAccountRepositoryPort repository) {
        return new SocialAccountQueryService(repository);
    }

    @Bean
    TaxProfileManagementService taxProfileManagementService(TaxProfileRepositoryPort repository,
                                                            KycGatewayPort kycGateway,
                                                            KocAuditLogPort auditLog,
                                                            @Value("${app.kyc.document-hmac-key:}")
                                                            String documentHmacKey) {
        return new TaxProfileManagementService(repository, kycGateway, auditLog, documentHmacKey);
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

    /**
     * OAuth TikTok/Facebook/Instagram — fix A1: follower/engagement chỉ ghi qua
     * OAuth; token mã hóa (A4). Registry dispatch theo platform của social account.
     */
    @Bean
    SocialOAuthService socialOAuthService(SocialAccountRepositoryPort accounts,
                                          OAuthStateStorePort stateStore,
                                          List<PlatformApiPort> apiClients,
                                          TokenCipherPort tokenCipher,
                                          KocAuditLogPort auditLog,
                                          Clock clock) {
        return new SocialOAuthService(accounts, stateStore, platformRegistry(apiClients),
                tokenCipher, auditLog, clock);
    }

    /** Re-verify định kỳ chống follow ảo (fix A4) — mọi platform có OAuth adapter. */
    @Bean
    ReverifyService reverifyService(SocialAccountRepositoryPort accounts,
                                    List<PlatformApiPort> apiClients,
                                    TokenCipherPort tokenCipher,
                                    KocAuditLogPort auditLog,
                                    Clock clock) {
        return new ReverifyService(accounts, platformRegistry(apiClients), tokenCipher,
                auditLog, clock);
    }

    /** BIZ-5 — tra cứu bài MXH cho final-verify (content-service gọi qua internal API). */
    @Bean
    SocialVideoQueryService socialVideoQueryService(SocialAccountRepositoryPort accounts,
                                                    List<PlatformApiPort> apiClients,
                                                    TokenCipherPort tokenCipher,
                                                    Clock clock) {
        return new SocialVideoQueryService(accounts, platformRegistry(apiClients), tokenCipher, clock);
    }

    /** Map&lt;PlatformType, adapter&gt; cho dispatch — platform trùng → fail-fast. */
    private static Map<PlatformType, PlatformApiPort> platformRegistry(List<PlatformApiPort> clients) {
        return clients.stream().collect(java.util.stream.Collectors.toUnmodifiableMap(
                PlatformApiPort::platform, c -> c));
    }
}
