package com.influencer.koc.api.web.request;

import com.influencer.koc.core.application.port.out.KycGatewayPort;
import com.influencer.koc.core.application.port.out.OAuthStateStorePort;
import com.influencer.koc.core.application.port.out.PlatformApiPort;
import com.influencer.koc.core.application.port.out.YouTubePublishingPort;
import com.influencer.koc.core.domain.exception.YouTubeAuthorizationException;
import com.influencer.koc.core.domain.model.PlatformType;
import com.influencer.koc.core.domain.model.SocialAccount;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.startsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * OAuth liên kết MXH: authorize-url (JWT KOC) và callback (public, browser redirect).
 * SocialOAuthService THẬT + PlatformApiPort mock → không gọi TikTok/YouTube thật.
 */
class SocialOAuthCallbackRequestTest extends ApiWebMvcTestBase {

    private static final String BASE = "/api/v1/social-accounts/oauth";
    private static final String CALLBACK = BASE + "/callback";
    private static final String ERR = FRONTEND + "/koc/onboarding?oauth_status=error";
    private static final String GENERIC_ERR = ERR + "&message=Khong%20the%20xac%20minh%20tai%20khoan.%20Vui%20long%20thu%20lai.";

    private final UUID user = UUID.randomUUID();
    private final UUID kocId = UUID.randomUUID();
    private final UUID accountId = UUID.randomUUID();

    @BeforeEach
    void stubs() {
        when(kocQuery.getMine(user)).thenReturn(Fixtures.profile(kocId, user));
        when(platformRepo.findByCode(any())).thenAnswer(inv -> Optional.of(Fixtures.platform(inv.getArgument(0), true)));
        when(kycGateway.getRecord(kocId)).thenReturn(Optional.of(new KycGatewayPort.KycRecord("APPROVED", null, null)));
        when(tokenCipher.encrypt(anyString())).thenReturn("enc");
    }

    private void accountOf(UUID owner, PlatformType platform) {
        when(socialRepo.findById(accountId)).thenReturn(Optional.of(Fixtures.account(accountId, owner, platform)));
    }

    private void validState() {
        when(oauthStates.consume("st-ok")).thenReturn(new OAuthStateStorePort.OAuthState(kocId, accountId, "verifier"));
    }

    private static String decode(String location) {
        return URLDecoder.decode(location, StandardCharsets.UTF_8);
    }

    @Nested
    class Callback {
        @Test
        void happyTikTokRedirectThanhCongKemSoLieu() throws Exception {
            validState();
            accountOf(kocId, PlatformType.TIKTOK);
            when(tiktokApi.exchangeCode("code-ok", "verifier"))
                    .thenReturn(new PlatformApiPort.PlatformToken("at", "rt", 3600L, "open-1"));
            when(tiktokApi.fetchUserInfo("at"))
                    .thenReturn(new PlatformApiPort.PlatformUserInfo("KOC A", 2000, 100L, "open-1", "u1", null));
            when(socialRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));

            mvc.perform(get(CALLBACK).param("code", "code-ok").param("state", "st-ok"))
                    .andExpect(status().isFound())
                    .andExpect(header().string("Location",
                            FRONTEND + "/koc/onboarding?oauth_status=success&platform=TikTok&followers=2000&engagement=5.00"));
            verify(socialRepo).save(any(SocialAccount.class));
        }

        @Test
        void khongCanJwt_tokenRacCungKhongChan() throws Exception {
            // Endpoint public: không có state → vẫn vào controller và redirect lỗi, không phải 401.
            mvc.perform(get(CALLBACK)).andExpect(status().isFound())
                    .andExpect(header().string("Location", GENERIC_ERR));
        }

        @ParameterizedTest(name = "[{index}] state=''{0}''")
        @ValueSource(strings = {"", " ", "\t"})
        void stateRongHoacToanKhoangTrangThiRedirectLoi(String state) throws Exception {
            mvc.perform(get(CALLBACK).param("code", "code-ok").param("state", state))
                    .andExpect(status().isFound()).andExpect(header().string("Location", GENERIC_ERR));
            verifyNoInteractions(oauthStates, tiktokApi);
        }

        @Test
        void thieuStateThiRedirectLoiVaKhongDungStateStore() throws Exception {
            mvc.perform(get(CALLBACK).param("code", "code-ok"))
                    .andExpect(status().isFound()).andExpect(header().string("Location", GENERIC_ERR));
            verifyNoInteractions(oauthStates, tiktokApi);
        }

        @ParameterizedTest(name = "[{index}] code=''{0}''")
        @ValueSource(strings = {"", "   "})
        void codeRongThiRedirectLoiVaKhongTieuThuState(String code) throws Exception {
            mvc.perform(get(CALLBACK).param("code", code).param("state", "st-ok"))
                    .andExpect(status().isFound()).andExpect(header().string("Location", GENERIC_ERR));
            verify(oauthStates, never()).consume(any());
            verifyNoInteractions(tiktokApi);
        }

        @Test
        void thieuCode_nguoiDungTuChoiTrenPlatformThiRedirectLoi() throws Exception {
            mvc.perform(get(CALLBACK).param("state", "st-ok").param("error", "access_denied"))
                    .andExpect(status().isFound()).andExpect(header().string("Location", GENERIC_ERR));
            verify(oauthStates, never()).consume(any());
        }

        @ParameterizedTest(name = "[{index}] state={0}")
        @ValueSource(strings = {"st-het-han", "khong-ton-tai", "' OR 1=1 --", "<script>alert(1)</script>"})
        void stateSaiHoacHetHanThiRedirectLoi(String state) throws Exception {
            mvc.perform(get(CALLBACK).param("code", "code-ok").param("state", state))
                    .andExpect(status().isFound()).andExpect(header().string("Location", GENERIC_ERR));
            verify(oauthStates).consume(state);
            verifyNoInteractions(tiktokApi);
        }

        @Test
        void stateTroToiTaiKhoanKhongConThiRedirectLoi() throws Exception {
            validState();
            mvc.perform(get(CALLBACK).param("code", "code-ok").param("state", "st-ok"))
                    .andExpect(status().isFound()).andExpect(header().string("Location", GENERIC_ERR));
            verifyNoInteractions(tiktokApi);
        }

        @Test
        void stateCuaKocKhacThiRedirectLoiKemLyDo() throws Exception {
            validState();
            accountOf(UUID.randomUUID(), PlatformType.TIKTOK);
            var result = mvc.perform(get(CALLBACK).param("code", "code-ok").param("state", "st-ok"))
                    .andExpect(status().isFound())
                    .andExpect(header().string("Location", startsWith(ERR + "&message="))).andReturn();
            assertThat(decode(result.getResponse().getHeader("Location"))).contains("Tài khoản không thuộc KOC trong state");
            verifyNoInteractions(tiktokApi);
        }

        @Test
        void chuaKycThiRedirectLoiYeuCauXacMinh() throws Exception {
            validState();
            accountOf(kocId, PlatformType.TIKTOK);
            when(kycGateway.getRecord(kocId)).thenReturn(Optional.of(new KycGatewayPort.KycRecord("PENDING", null, null)));
            var result = mvc.perform(get(CALLBACK).param("code", "code-ok").param("state", "st-ok"))
                    .andExpect(status().isFound()).andReturn();
            assertThat(decode(result.getResponse().getHeader("Location"))).contains("xác minh danh tính");
            verifyNoInteractions(tiktokApi);
        }

        @Test
        void platformChuaHoTroOAuthThiRedirectLoi() throws Exception {
            validState();
            accountOf(kocId, PlatformType.INSTAGRAM); // không có PlatformApiPort cho INSTAGRAM
            mvc.perform(get(CALLBACK).param("code", "code-ok").param("state", "st-ok"))
                    .andExpect(status().isFound()).andExpect(header().string("Location", GENERIC_ERR));
        }

        @Test
        void codeSaiPlatformTuChoiDoiTokenThiRedirectLoiVaGhiAudit() throws Exception {
            validState();
            accountOf(kocId, PlatformType.TIKTOK);
            when(tiktokApi.exchangeCode("code-sai", "verifier")).thenThrow(new IllegalStateException("invalid_grant"));
            mvc.perform(get(CALLBACK).param("code", "code-sai").param("state", "st-ok"))
                    .andExpect(status().isFound()).andExpect(header().string("Location", GENERIC_ERR));
            verify(auditLog).append(any());
            verify(socialRepo, never()).save(any());
        }

        @Test
        void tiktokOpenIdKhongKhopThiRedirectLoi() throws Exception {
            validState();
            accountOf(kocId, PlatformType.TIKTOK);
            when(tiktokApi.exchangeCode("code-ok", "verifier"))
                    .thenReturn(new PlatformApiPort.PlatformToken("at", "rt", 3600L, "open-1"));
            when(tiktokApi.fetchUserInfo("at"))
                    .thenReturn(new PlatformApiPort.PlatformUserInfo("KOC A", 2000, 100L, "open-KHAC", null, null));
            mvc.perform(get(CALLBACK).param("code", "code-ok").param("state", "st-ok"))
                    .andExpect(status().isFound()).andExpect(header().string("Location", GENERIC_ERR));
            verify(socialRepo, never()).save(any());
        }

        @Test
        void kenhDaLienKetTaiKhoanKhacThiMaTrung() throws Exception {
            validState();
            accountOf(kocId, PlatformType.TIKTOK);
            when(tiktokApi.exchangeCode("code-ok", "verifier"))
                    .thenReturn(new PlatformApiPort.PlatformToken("at", "rt", 3600L, "open-1"));
            when(tiktokApi.fetchUserInfo("at"))
                    .thenReturn(new PlatformApiPort.PlatformUserInfo("KOC A", 2000, 100L, "open-1", null, null));
            when(socialRepo.save(any())).thenThrow(
                    new RuntimeException("dup", new java.sql.SQLException("duplicate key", "23505")));
            mvc.perform(get(CALLBACK).param("code", "code-ok").param("state", "st-ok"))
                    .andExpect(status().isFound())
                    .andExpect(header().string("Location", containsString("error_code=OAUTH_DUPLICATE_ACCOUNT")));
        }

        @Test
        void loiUyQuyenYouTubeTraErrorCode() throws Exception {
            validState();
            accountOf(kocId, PlatformType.TIKTOK);
            when(tiktokApi.exchangeCode(any(), any()))
                    .thenThrow(new YouTubeAuthorizationException("exchange", "SCOPE_MISSING", "Thiếu quyền"));
            mvc.perform(get(CALLBACK).param("code", "c").param("state", "st-ok"))
                    .andExpect(status().isFound())
                    .andExpect(header().string("Location", containsString("error_code=SCOPE_MISSING")));
        }

        @Test
        void hetQuotaYouTubeTraThongDiepQuota() throws Exception {
            validState();
            accountOf(kocId, PlatformType.TIKTOK);
            when(tiktokApi.exchangeCode(any(), any())).thenThrow(new YouTubePublishingPort.Failure("QUOTA_EXCEEDED"));
            var result = mvc.perform(get(CALLBACK).param("code", "c").param("state", "st-ok"))
                    .andExpect(status().isFound())
                    .andExpect(header().string("Location", containsString("error_code=QUOTA_EXCEEDED"))).andReturn();
            assertThat(decode(result.getResponse().getHeader("Location"))).contains("hết lượt API YouTube");
        }
    }

    @Nested
    class AuthorizeUrl {
        @Test
        void happyTikTokTraUrlVaLuuState() throws Exception {
            accountOf(kocId, PlatformType.TIKTOK);
            when(tiktokApi.buildAuthUrl(anyString(), anyString())).thenReturn("https://tiktok.test/auth");
            mvc.perform(get(BASE + "/{id}/authorize-url", accountId).with(koc(user)))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.url").value("https://tiktok.test/auth"));
            verify(oauthStates).save(anyString(), eq(kocId), eq(accountId), anyString());
        }

        @Test
        void happyPostingTikTok() throws Exception {
            accountOf(kocId, PlatformType.TIKTOK);
            when(tiktokApi.buildPostingAuthUrl(anyString(), anyString())).thenReturn("https://tiktok.test/post");
            mvc.perform(get(BASE + "/{id}/posting-authorize-url", accountId).with(koc(user)))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.url").value("https://tiktok.test/post"));
        }

        @Test
        void postingChoFacebookThi400() throws Exception {
            accountOf(kocId, PlatformType.FACEBOOK);
            mvc.perform(get(BASE + "/{id}/posting-authorize-url", accountId).with(koc(user)))
                    .andExpectAll(badRequest("REQ_003"));
        }

        @ParameterizedTest
        @ValueSource(strings = {"abc", "123", "00000000-0000-0000-0000-00000000000g"})
        void uuidSaiThi400(String bad) throws Exception {
            mvc.perform(get(BASE + "/{id}/authorize-url", bad).with(koc(user))).andExpectAll(badRequest("REQ_002"));
            mvc.perform(get(BASE + "/{id}/posting-authorize-url", bad).with(koc(user))).andExpectAll(badRequest("REQ_002"));
        }

        @Test
        void taiKhoanKhongTonTaiThi404() throws Exception {
            mvc.perform(get(BASE + "/{id}/authorize-url", accountId).with(koc(user))).andExpectAll(notFound("KOC_004"));
        }

        @Test
        void taiKhoanCuaNguoiKhacThi403() throws Exception {
            accountOf(UUID.randomUUID(), PlatformType.TIKTOK);
            mvc.perform(get(BASE + "/{id}/authorize-url", accountId).with(koc(user))).andExpectAll(forbidden());
            verifyNoInteractions(oauthStates);
        }

        @Test
        void platformBiTatThi403() throws Exception {
            accountOf(kocId, PlatformType.TIKTOK);
            when(platformRepo.findByCode(PlatformType.TIKTOK)).thenReturn(Optional.of(Fixtures.platform(PlatformType.TIKTOK, false)));
            mvc.perform(get(BASE + "/{id}/authorize-url", accountId).with(koc(user))).andExpectAll(forbidden());
        }

        @Test
        void chuaKycThi403() throws Exception {
            accountOf(kocId, PlatformType.TIKTOK);
            when(kycGateway.getRecord(kocId)).thenReturn(Optional.empty());
            mvc.perform(get(BASE + "/{id}/authorize-url", accountId).with(koc(user))).andExpectAll(forbidden());
        }

        @Test
        void platformChuaCoAdapterOAuthThi400() throws Exception {
            accountOf(kocId, PlatformType.INSTAGRAM);
            mvc.perform(get(BASE + "/{id}/authorize-url", accountId).with(koc(user))).andExpectAll(badRequest("REQ_003"));
        }

        @Test
        void quyen() throws Exception {
            mvc.perform(get(BASE + "/{id}/authorize-url", accountId)).andExpect(status().isUnauthorized());
            mvc.perform(get(BASE + "/{id}/authorize-url", accountId).with(admin())).andExpectAll(forbidden());
            mvc.perform(get(BASE + "/{id}/posting-authorize-url", accountId).with(business())).andExpectAll(forbidden());
        }
    }
}
