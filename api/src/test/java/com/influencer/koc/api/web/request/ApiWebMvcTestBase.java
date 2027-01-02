package com.influencer.koc.api.web.request;

import com.influencer.koc.api.security.SecurityConfig;
import com.influencer.koc.api.web.InternalKycController;
import com.influencer.koc.api.web.InternalProfileController;
import com.influencer.koc.api.web.InternalSocialController;
import com.influencer.koc.api.web.InternalSocialPlatformController;
import com.influencer.koc.api.web.InternalTikTokPostingController;
import com.influencer.koc.api.web.InternalYouTubePublishingController;
import com.influencer.koc.api.web.KocController;
import com.influencer.koc.api.web.KycController;
import com.influencer.koc.api.web.PayoutAccountController;
import com.influencer.koc.api.web.SocialAccountController;
import com.influencer.koc.api.web.SocialOAuthController;
import com.influencer.koc.api.web.SocialPlatformController;
import com.influencer.koc.api.web.TaxProfileController;
import com.influencer.koc.api.web.TikTokPostingInfoController;
import com.influencer.koc.api.web.error.GlobalExceptionHandler;
import com.influencer.koc.core.application.port.in.GetKocProfileQuery;
import com.influencer.koc.core.application.port.in.GetKycQuery;
import com.influencer.koc.core.application.port.in.GetSocialAccountQuery;
import com.influencer.koc.core.application.port.in.GetSocialVideoQuery;
import com.influencer.koc.core.application.port.in.GetTikTokPostingInfo;
import com.influencer.koc.core.application.port.in.ManageKycSessionUseCase;
import com.influencer.koc.core.application.port.in.ManageSocialAccountUseCase;
import com.influencer.koc.core.application.port.in.ManageSocialPlatformUseCase;
import com.influencer.koc.core.application.port.in.ManageTaxProfileUseCase;
import com.influencer.koc.core.application.port.in.ReverifyUseCase;
import com.influencer.koc.core.application.port.out.KocAuditLogPort;
import com.influencer.koc.core.application.port.out.KocProfileRepositoryPort;
import com.influencer.koc.core.application.port.out.KycGatewayPort;
import com.influencer.koc.core.application.port.out.OAuthStateStorePort;
import com.influencer.koc.core.application.port.out.PayoutAccountRepositoryPort;
import com.influencer.koc.core.application.port.out.PlatformApiPort;
import com.influencer.koc.core.application.port.out.SocialAccountRepositoryPort;
import com.influencer.koc.core.application.port.out.SocialPlatformRepositoryPort;
import com.influencer.koc.core.application.port.out.TaxProfileRepositoryPort;
import com.influencer.koc.core.application.port.out.TokenCipherPort;
import com.influencer.koc.core.application.service.KocProfileManagementService;
import com.influencer.koc.core.application.service.PayoutAccountService;
import com.influencer.koc.core.application.service.SocialOAuthService;
import com.influencer.koc.core.application.service.YouTubePublishingService;
import com.influencer.koc.core.domain.model.PlatformType;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultMatcher;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Nền chung cho test dữ liệu request đầu vào: 1 context @WebMvcTest dùng chung cho mọi controller
 * (SecurityConfig thật + GlobalExceptionHandler thật + @PreAuthorize thật), use case/port là mock.
 *
 * <p>PayoutAccountService và SocialOAuthService dùng bản THẬT (port bên dưới là mock) để kiểm luôn
 * luật định dạng số tài khoản/BIN và luật state/code OAuth khi đi qua HTTP. Không gọi TikTok/YouTube
 * thật: PlatformApiPort là mock.</p>
 */
@WebMvcTest
@Import({ApiWebMvcTestBase.Wiring.class, com.influencer.koc.api.web.JacksonRequestConfig.class,
        com.influencer.koc.api.web.StrictJsonMvcConfig.class})
@TestPropertySource(properties = {
        "app.security.jwk-set-uri=http://127.0.0.1:1/never-called/jwks.json",
        "app.security.allowed-origins=http://localhost:5173",
        "app.internal.secret=" + ApiWebMvcTestBase.INTERNAL_SECRET,
        "app.kyc.document-hmac-key=fixture-document-hmac-key",
        "app.oauth.frontend-url=" + ApiWebMvcTestBase.FRONTEND
})
public abstract class ApiWebMvcTestBase {

    static final String INTERNAL_SECRET = "fixture-internal-secret";
    static final String FRONTEND = "http://fe.test";
    static final Instant NOW = Instant.parse("2027-01-01T00:00:00Z");

    @TestConfiguration
    @Import({SecurityConfig.class, GlobalExceptionHandler.class,
            KocController.class, KycController.class, PayoutAccountController.class, TaxProfileController.class,
            SocialAccountController.class, SocialOAuthController.class, SocialPlatformController.class,
            TikTokPostingInfoController.class,
            InternalKycController.class, InternalProfileController.class, InternalSocialController.class,
            InternalSocialPlatformController.class, InternalTikTokPostingController.class,
            InternalYouTubePublishingController.class})
    static class Wiring {
        @Bean
        PayoutAccountService payoutAccountService(PayoutAccountRepositoryPort repo, KocAuditLogPort audit) {
            return new PayoutAccountService(repo, audit);
        }

        @Bean
        SocialOAuthService socialOAuthService(SocialAccountRepositoryPort accounts, OAuthStateStorePort states,
                                              PlatformApiPort tiktokApi, TokenCipherPort cipher,
                                              KocAuditLogPort audit, SocialPlatformRepositoryPort platforms,
                                              KycGatewayPort kyc) {
            return new SocialOAuthService(accounts, states, Map.of(PlatformType.TIKTOK, tiktokApi), cipher, audit,
                    Clock.fixed(NOW, ZoneOffset.UTC), platforms, kyc);
        }
    }

    @Autowired protected MockMvc mvc;

    // --- use case / query (mock) ---
    @MockitoBean protected KocProfileManagementService profileManagement; // cũng là ManageKocProfileUseCase
    @MockitoBean protected GetKocProfileQuery kocQuery;
    @MockitoBean protected GetSocialAccountQuery socialQuery;
    @MockitoBean protected ManageKycSessionUseCase kycSession;
    @MockitoBean protected GetKycQuery kycQuery;
    @MockitoBean protected ManageTaxProfileUseCase taxUseCase;
    @MockitoBean protected ManageSocialAccountUseCase socialUseCase;
    @MockitoBean protected ReverifyUseCase reverifyUseCase;
    @MockitoBean protected GetSocialVideoQuery videoQuery;
    @MockitoBean protected ManageSocialPlatformUseCase platformUseCase;
    @MockitoBean protected GetTikTokPostingInfo tiktokPosting;
    @MockitoBean protected YouTubePublishingService youtubePublishing;

    // --- port (mock) ---
    @MockitoBean protected KycGatewayPort kycGateway;
    @MockitoBean protected KocProfileRepositoryPort profileRepo;
    @MockitoBean protected SocialAccountRepositoryPort socialRepo;
    @MockitoBean protected TaxProfileRepositoryPort taxRepo;
    @MockitoBean protected PayoutAccountRepositoryPort payoutRepo;
    @MockitoBean protected KocAuditLogPort auditLog;
    @MockitoBean protected OAuthStateStorePort oauthStates;
    @MockitoBean protected TokenCipherPort tokenCipher;
    @MockitoBean protected SocialPlatformRepositoryPort platformRepo;
    @MockitoBean protected PlatformApiPort tiktokApi;

    // --- JWT giả (không decode, không gọi JWKS) ---
    protected static RequestPostProcessor as(String role, UUID userId) {
        return SecurityMockMvcRequestPostProcessors.jwt()
                .jwt(j -> j.subject(userId.toString()).claim("role", role))
                .authorities(new SimpleGrantedAuthority("ROLE_" + role.toUpperCase(Locale.ROOT)));
    }

    protected static RequestPostProcessor koc(UUID userId) { return as("koc", userId); }
    protected static RequestPostProcessor koc() { return koc(UUID.randomUUID()); }
    protected static RequestPostProcessor admin() { return as("admin", UUID.randomUUID()); }
    protected static RequestPostProcessor business() { return as("business", UUID.randomUUID()); }
    protected static RequestPostProcessor moderator() { return as("moderator", UUID.randomUUID()); }

    protected static final MediaType JSON = MediaType.APPLICATION_JSON;

    /** Body lỗi thống nhất của GlobalExceptionHandler. */
    protected static ResultMatcher[] error(int httpStatus, String code) {
        return new ResultMatcher[]{status().is(httpStatus), jsonPath("$.code").value(code),
                jsonPath("$.status").value(httpStatus)};
    }

    protected static ResultMatcher[] badRequest(String code) { return error(400, code); }
    protected static ResultMatcher[] forbidden() { return error(403, "KOC_002"); }
    protected static ResultMatcher[] notFound(String code) { return error(404, code); }
}
