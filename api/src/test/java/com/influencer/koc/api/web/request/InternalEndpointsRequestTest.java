package com.influencer.koc.api.web.request;

import com.influencer.koc.core.application.port.in.GetSocialVideoQuery;
import com.influencer.koc.core.application.port.out.KycGatewayPort;
import com.influencer.koc.core.application.port.out.TikTokPostingPort;
import com.influencer.koc.core.application.port.out.YouTubePublishingPort;
import com.influencer.koc.core.domain.exception.BadRequestException;
import com.influencer.koc.core.domain.exception.KocProfileNotFoundException;
import com.influencer.koc.core.domain.exception.SocialAccountNotFoundException;
import com.influencer.koc.core.domain.model.PlatformType;
import com.influencer.koc.core.domain.util.DocumentHash;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * /api/v1/internal/** — không JWT, chỉ X-Internal-Secret (so constant-time trong controller).
 * Secret sai/thiếu → 403 KOC_002 (OperationNotPermittedException).
 */
class InternalEndpointsRequestTest extends ApiWebMvcTestBase {

    private static final String P = "/api/v1/internal/koc-profiles";
    private static final String H = "X-Internal-Secret";
    private final UUID kocId = UUID.randomUUID();

    private static MockHttpServletRequestBuilder withSecret(MockHttpServletRequestBuilder b) {
        return b.header(H, INTERNAL_SECRET);
    }

    /** Mọi endpoint internal: thiếu / rỗng / sai / lệch hoa-thường / thừa khoảng trắng → 403, không chạm port. */
    @ParameterizedTest(name = "[{index}] {0} {1}")
    @org.junit.jupiter.params.provider.CsvSource({
            "GET,/api/v1/internal/koc-profiles/{id}/kyc-status",
            "GET,/api/v1/internal/koc-profiles/{id}/tax-id-hash",
            "GET,/api/v1/internal/koc-profiles/{id}/eligibility",
            "GET,/api/v1/internal/koc-profiles/by-user-id/{id}",
            "GET,/api/v1/internal/koc-profiles/{id}/summary",
            "GET,/api/v1/internal/koc-profiles/by-code/{id}",
            "GET,/api/v1/internal/koc-profiles/{id}/payout-account",
            "PUT,/api/v1/internal/koc-profiles/{id}/reputation",
            "GET,/api/v1/internal/social/tiktok/videos/{id}/v1",
            "GET,/api/v1/internal/social-platforms",
            "POST,/api/v1/internal/tiktok-posting/init",
            "POST,/api/v1/internal/youtube-posting/check"})
    void secretThieuHoacSaiThi403(String method, String url) throws Exception {
        String body = "{\"kocId\":\"" + kocId + "\",\"accountId\":\"" + UUID.randomUUID() + "\",\"passed\":\"true\"}";
        String[] wrong = {null, "", "sai-secret", INTERNAL_SECRET.toUpperCase(), INTERNAL_SECRET + " ", " " + INTERNAL_SECRET,
                INTERNAL_SECRET.substring(1)};
        for (String secret : wrong) {
            var req = request(HttpMethod.valueOf(method), url.replace("{id}", kocId.toString())).contentType(JSON).content(body);
            if (secret != null) req.header(H, secret);
            mvc.perform(req).andExpectAll(forbidden());
        }
        verifyNoInteractions(profileRepo, taxRepo, payoutRepo, videoQuery, platformUseCase, tiktokPosting, youtubePublishing,
                profileManagement);
    }

    @Test
    void jwtKhongThayDuocSecret() throws Exception {
        mvc.perform(get(P + "/{id}/summary", kocId).with(admin())).andExpectAll(forbidden());
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc", "123", "00000000-0000-0000-0000-00000000000z"})
    void uuidSaiTrenPathThi400Req002(String bad) throws Exception {
        for (String path : new String[]{"/{id}/kyc-status", "/{id}/tax-id-hash", "/{id}/eligibility", "/by-user-id/{id}",
                "/{id}/summary", "/{id}/payout-account"}) {
            mvc.perform(withSecret(get(P + path, bad))).andExpectAll(badRequest("REQ_002"));
        }
        mvc.perform(withSecret(put(P + "/{id}/reputation", bad)).contentType(JSON).content("{}"))
                .andExpectAll(badRequest("REQ_002"));
        mvc.perform(withSecret(get("/api/v1/internal/social/tiktok/videos/{k}/v1", bad))).andExpectAll(badRequest("REQ_002"));
    }

    @Nested
    class KycStatusAndTaxHash {
        @BeforeEach
        void stubProfile() {
            when(profileRepo.findById(kocId)).thenReturn(Optional.of(Fixtures.profile(kocId, UUID.randomUUID())));
        }

        @Test
        void happyChuaKycThiNotStartedVaDocumentMatchedNull() throws Exception {
            mvc.perform(withSecret(get(P + "/{id}/kyc-status", kocId)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.kocId").value(kocId.toString()))
                    .andExpect(jsonPath("$.kycStatus").value("NOT_STARTED"))
                    .andExpect(jsonPath("$.profileCompleted").value(true))
                    .andExpect(jsonPath("$.socialAccountCount").value(0))
                    .andExpect(jsonPath("$.documentMatched").isEmpty());
        }

        @Test
        void cccdKhopHoacLech() throws Exception {
            String hash = DocumentHash.of("079212345678", "fixture-document-hmac-key");
            when(kycGateway.getRecord(kocId)).thenReturn(Optional.of(new KycGatewayPort.KycRecord("APPROVED", null, hash)));
            when(taxRepo.findByKocId(kocId)).thenReturn(Optional.of(Fixtures.tax(kocId, "079212345678")));
            mvc.perform(withSecret(get(P + "/{id}/kyc-status", kocId)))
                    .andExpect(jsonPath("$.kycStatus").value("APPROVED")).andExpect(jsonPath("$.documentMatched").value(true));
            when(taxRepo.findByKocId(kocId)).thenReturn(Optional.of(Fixtures.tax(kocId, "079200000000")));
            mvc.perform(withSecret(get(P + "/{id}/kyc-status", kocId))).andExpect(jsonPath("$.documentMatched").value(false));
        }

        @Test
        void kocKhongTonTaiThi404() throws Exception {
            mvc.perform(withSecret(get(P + "/{id}/kyc-status", UUID.randomUUID()))).andExpectAll(notFound("KOC_001"));
        }

        @Test
        void taxIdHashKhongBaoGioTraPlaintext() throws Exception {
            mvc.perform(withSecret(get(P + "/{id}/tax-id-hash", kocId)))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.hash").isEmpty());
            when(taxRepo.findByKocId(kocId)).thenReturn(Optional.of(Fixtures.tax(kocId, "079212345678")));
            mvc.perform(withSecret(get(P + "/{id}/tax-id-hash", kocId)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.hash").isNotEmpty())
                    .andExpect(content().string(not(containsString("079212345678"))));
        }

        @Test
        void taxIdNumberRongThiHashNull() throws Exception {
            when(taxRepo.findByKocId(kocId)).thenReturn(Optional.of(Fixtures.tax(kocId, "   ")));
            mvc.perform(withSecret(get(P + "/{id}/tax-id-hash", kocId))).andExpect(jsonPath("$.hash").isEmpty());
        }
    }

    @Nested
    class ProfileLookups {
        @Test
        void eligibility() throws Exception {
            when(profileRepo.findById(kocId)).thenReturn(Optional.of(Fixtures.profile(kocId, UUID.randomUUID())));
            mvc.perform(withSecret(get(P + "/{id}/eligibility", kocId)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.eligibleForInvitation").value(false))
                    .andExpect(jsonPath("$.verifiedSocialAccounts").value(0));
            mvc.perform(withSecret(get(P + "/{id}/eligibility", UUID.randomUUID()))).andExpectAll(notFound("KOC_001"));
        }

        @Test
        void byUserIdVaSummaryVaByCode() throws Exception {
            UUID userId = UUID.randomUUID();
            var profile = Fixtures.profile(kocId, userId);
            when(profileRepo.findByUserId(userId)).thenReturn(Optional.of(profile));
            when(profileRepo.findById(kocId)).thenReturn(Optional.of(profile));
            when(profileRepo.findByCode("KOC-TEST1")).thenReturn(Optional.of(profile));
            mvc.perform(withSecret(get(P + "/by-user-id/{id}", userId)))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.kocId").value(kocId.toString()));
            mvc.perform(withSecret(get(P + "/{id}/summary", kocId)))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.fullName").value("Nguyen Van A"));
            mvc.perform(withSecret(get(P + "/by-code/{c}", "KOC-TEST1")))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(kocId.toString()));
        }

        @Test
        void khongTimThayThi404() throws Exception {
            mvc.perform(withSecret(get(P + "/by-user-id/{id}", UUID.randomUUID()))).andExpectAll(notFound("KOC_001"));
            mvc.perform(withSecret(get(P + "/{id}/summary", UUID.randomUUID()))).andExpectAll(notFound("KOC_001"));
            mvc.perform(withSecret(get(P + "/by-code/{c}", "KHONG-CO"))).andExpectAll(notFound("KOC_001"));
        }

        @Test
        void payoutAccount200Hoac404() throws Exception {
            when(payoutRepo.findByKocId(kocId)).thenReturn(Optional.of(Fixtures.payout(kocId)));
            mvc.perform(withSecret(get(P + "/{id}/payout-account", kocId)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.bankBin").value("970436"))
                    .andExpect(jsonPath("$.accountNumber").value("0123456789"))
                    .andExpect(jsonPath("$.accountHolderName").value("NGUYEN VAN A"));
            mvc.perform(withSecret(get(P + "/{id}/payout-account", UUID.randomUUID()))).andExpect(status().isNotFound());
        }
    }

    @Nested
    class Reputation {
        private static final String URL = P + "/{id}/reputation";

        @BeforeEach
        void stubReputation() {
            when(profileManagement.updateReputation(eq(kocId), any(), anyBoolean()))
                    .thenReturn(Fixtures.profile(kocId, UUID.randomUUID()));
        }

        @Test
        void happyPassVoiEngagement() throws Exception {
            mvc.perform(withSecret(put(URL, kocId)).contentType(JSON).content("{\"engagementRate\":\" 4.5 \",\"passed\":\"true\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.kocId").value(kocId.toString()))
                    .andExpect(jsonPath("$.reputationScore").value("2.50"));
            verify(profileManagement).updateReputation(kocId, new BigDecimal("4.5"), true);
        }

        @Test
        void happyJsonBooleanVaSoDuocEpThanhChuoi() throws Exception {
            mvc.perform(withSecret(put(URL, kocId)).contentType(JSON).content("{\"engagementRate\":3,\"passed\":true}"))
                    .andExpect(status().isOk());
            verify(profileManagement).updateReputation(kocId, new BigDecimal("3"), true);
        }

        @Test
        void happyFailKhongEngagement() throws Exception {
            mvc.perform(withSecret(put(URL, kocId)).contentType(JSON).content("{\"passed\":\"false\"}"))
                    .andExpect(status().isOk());
            verify(profileManagement).updateReputation(kocId, null, false);
        }

        /** Đúng payload content-service (KocReputationAdapter) gửi: passed boolean JSON, engagementRate chuỗi. */
        @Test
        void payloadThatCuaContentServiceVanNhan() throws Exception {
            mvc.perform(withSecret(put(URL, kocId)).contentType(JSON).content("{\"engagementRate\":\"4.5\",\"passed\":true}"))
                    .andExpect(status().isOk());
            mvc.perform(withSecret(put(URL, kocId)).contentType(JSON).content("{\"engagementRate\":\"\",\"passed\":false}"))
                    .andExpect(status().isOk());
        }

        @ParameterizedTest
        @ValueSource(strings = {"{\"passed\":[true]}", "{\"passed\":true,\"engagementRate\":{}}",
                "{\"passed\":true,\"engagementRate\":[1]}"})
        void passedHoacRateLaObjectHoacListThi400Req002(String body) throws Exception {
            mvc.perform(withSecret(put(URL, kocId)).contentType(JSON).content(body)).andExpectAll(badRequest("REQ_002"));
        }

        @Test
        void engagementRateLaBooleanThi400() throws Exception {
            mvc.perform(withSecret(put(URL, kocId)).contentType(JSON).content("{\"passed\":true,\"engagementRate\":true}"))
                    .andExpectAll(badRequest("REQ_003"));
        }

        @Test
        void khongBodyHoacJsonHongThi400() throws Exception {
            mvc.perform(withSecret(put(URL, kocId)).contentType(JSON)).andExpectAll(badRequest("REQ_002"));
            mvc.perform(withSecret(put(URL, kocId)).contentType(JSON).content("{")).andExpectAll(badRequest("REQ_002"));
            mvc.perform(withSecret(put(URL, kocId)).contentType(JSON).content("[]")).andExpectAll(badRequest("REQ_002"));
            mvc.perform(withSecret(put(URL, kocId)).contentType(JSON).content("{\"passed\":{}}")).andExpectAll(badRequest("REQ_002"));
            verify(profileManagement, never()).updateReputation(any(), any(), anyBoolean());
        }

        @Test
        void kocKhongTonTaiThi404() throws Exception {
            UUID other = UUID.randomUUID();
            when(profileManagement.updateReputation(eq(other), any(), anyBoolean()))
                    .thenThrow(new KocProfileNotFoundException("Không tìm thấy KOC"));
            mvc.perform(withSecret(put(URL, other)).contentType(JSON).content("{\"passed\":\"true\"}"))
                    .andExpectAll(notFound("KOC_001"));
        }

        @ParameterizedTest
        @ValueSource(strings = {"{}", "{\"passed\":\"yes\"}", "{\"passed\":\"1\"}", "{\"passed\":null}", "{\"engagementRate\":\"5\"}"})
        void passedThieuHoacSaiThi400(String body) throws Exception {
            mvc.perform(withSecret(put(URL, kocId)).contentType(JSON).content(body)).andExpect(status().isBadRequest());
            verify(profileManagement, never()).updateReputation(any(), any(), anyBoolean());
        }

        @ParameterizedTest
        @ValueSource(strings = {"abc", "1,5", "NaN"})
        void engagementRateSaiDinhDangThi400(String rate) throws Exception {
            mvc.perform(withSecret(put(URL, kocId)).contentType(JSON)
                            .content("{\"engagementRate\":\"" + rate + "\",\"passed\":\"true\"}"))
                    .andExpect(status().isBadRequest());
            verify(profileManagement, never()).updateReputation(any(), any(), anyBoolean());
        }

        @ParameterizedTest
        @ValueSource(strings = {"1e999999999", "12345678901234567890", "0.0000000000000000001"})
        void engagementRateVuotGioiHanThi400Req003(String rate) throws Exception {
            mvc.perform(withSecret(put(URL, kocId)).contentType(JSON)
                            .content("{\"engagementRate\":\"" + rate + "\",\"passed\":true}"))
                    .andExpectAll(badRequest("REQ_003"));
            verify(profileManagement, never()).updateReputation(any(), any(), anyBoolean());
        }

        @ParameterizedTest
        @ValueSource(strings = {"{\"passed\":\"TRUE\"}", "{\"passed\":\" true \"}", "{\"passed\":true,\"engagementRate\":\"\"}"})
        void passedKhongPhanBietHoaThuongVaRateRongLaNull(String body) throws Exception {
            mvc.perform(withSecret(put(URL, kocId)).contentType(JSON).content(body)).andExpect(status().isOk());
            verify(profileManagement).updateReputation(kocId, null, true);
        }

        @Test
        void passedSaiTraMaReq003() throws Exception {
            mvc.perform(withSecret(put(URL, kocId)).contentType(JSON).content("{\"passed\":\"yes\"}"))
                    .andExpectAll(badRequest("REQ_003"));
        }

        @Test
        void engagementRateAmVanChuyenXuongDomainDeXuLy() throws Exception {
            // domain: pass + engagement âm → tín hiệu mặc định 1
            mvc.perform(withSecret(put(URL, kocId)).contentType(JSON).content("{\"engagementRate\":\"-3\",\"passed\":\"true\"}"))
                    .andExpect(status().isOk());
            verify(profileManagement).updateReputation(kocId, new BigDecimal("-3"), true);
        }
    }

    @Nested
    class SocialVideoAndPlatforms {
        private static final String V = "/api/v1/internal/social/{p}/videos/{k}/{v}";

        @ParameterizedTest
        @ValueSource(strings = {"tiktok", "TIKTOK", "YouTube", "facebook", "instagram"})
        void happyPlatformKhongPhanBietHoaThuong(String platform) throws Exception {
            PlatformType type = PlatformType.valueOf(platform.toUpperCase());
            when(videoQuery.getVideo(kocId, type, "vid-1")).thenReturn(new GetSocialVideoQuery.VideoInfo(
                    kocId, type.name(), "vid-1", true, true, null, null, List.of(), null, 10, 2, 1, 0));
            mvc.perform(withSecret(get(V, platform, kocId, "vid-1")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.exists").value(true))
                    .andExpect(jsonPath("$.viewCount").value(10))
                    .andExpect(jsonPath("$.title").isEmpty());
        }

        @ParameterizedTest
        @ValueSource(strings = {"snapchat", "tik-tok", "x"})
        void platformKhongHopLeThi400Req003(String platform) throws Exception {
            mvc.perform(withSecret(get(V, platform, kocId, "vid-1"))).andExpectAll(badRequest("REQ_003"));
            verifyNoInteractions(videoQuery);
        }

        @Test
        void taiKhoanChuaLienKetThi404() throws Exception {
            when(videoQuery.getVideo(any(), any(), any())).thenThrow(new SocialAccountNotFoundException(UUID.randomUUID()));
            mvc.perform(withSecret(get(V, "tiktok", kocId, "vid-1"))).andExpectAll(notFound("KOC_004"));
        }

        @Test
        void listPlatformNoiBo() throws Exception {
            when(platformUseCase.list()).thenReturn(List.of(Fixtures.platform(PlatformType.YOUTUBE, true)));
            mvc.perform(withSecret(get("/api/v1/internal/social-platforms")))
                    .andExpect(status().isOk()).andExpect(jsonPath("$[0].code").value("YOUTUBE"));
        }
    }

    @Nested
    class TikTokInit {
        private static final String URL = "/api/v1/internal/tiktok-posting/init";
        private final UUID accountId = UUID.randomUUID();
        private final String valid = "{\"kocId\":\"" + kocId + "\",\"accountId\":\"" + accountId + "\",\"post\":{"
                + "\"settings\":{\"caption\":\"c\",\"privacy\":\"SELF_ONLY\",\"consent\":true},"
                + "\"mediaUrl\":\"https://media.test/v.mp4\",\"photo\":false,\"durationSeconds\":30}}";

        @Test
        void happyTraPublishId() throws Exception {
            when(tiktokPosting.initDirectPost(eq(kocId), eq(accountId), any())).thenReturn("pub-1");
            mvc.perform(withSecret(post(URL)).contentType(JSON).content(valid))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.publishId").value("pub-1"));
        }

        @Test
        void khongBodyHoacJsonHongThi400() throws Exception {
            mvc.perform(withSecret(post(URL)).contentType(JSON)).andExpectAll(badRequest("REQ_002"));
            mvc.perform(withSecret(post(URL)).contentType(JSON).content("{\"kocId\":\"abc\"}")).andExpectAll(badRequest("REQ_002"));
            mvc.perform(withSecret(post(URL)).contentType(JSON)
                    .content(valid.replace("\"durationSeconds\":30", "\"durationSeconds\":\"ba muoi\""))).andExpectAll(badRequest("REQ_002"));
            mvc.perform(withSecret(post(URL)).contentType(JSON)
                    .content(valid.replace("\"photo\":false", "\"photo\":\"khong\""))).andExpectAll(badRequest("REQ_002"));
            mvc.perform(withSecret(post(URL)).contentType(JSON)
                    .content(valid.replace("\"durationSeconds\":30", "\"durationSeconds\":30.5"))).andExpectAll(badRequest("REQ_002"));
            verifyNoInteractions(tiktokPosting);
        }

        @ParameterizedTest
        @ValueSource(strings = {"{}", "{\"kocId\":null}", "{\"accountId\":\"00000000-0000-0000-0000-000000000001\"}"})
        void thieuFieldBatBuocThi400(String body) throws Exception {
            mvc.perform(withSecret(post(URL)).contentType(JSON).content(body)).andExpectAll(badRequest("REQ_003"));
            verifyNoInteractions(tiktokPosting);
        }

        @Test
        void khongGuiDuocThi422KemHeader() throws Exception {
            doThrow(new TikTokPostingPort.NotSubmitted("privacy sai")).when(tiktokPosting).initDirectPost(any(), any(), any());
            mvc.perform(withSecret(post(URL)).contentType(JSON).content(valid))
                    .andExpect(status().isUnprocessableEntity())
                    .andExpect(header().string("X-TikTok-Post-Outcome", "not-submitted"))
                    .andExpect(jsonPath("$.rejection").value("privacy sai"));
            doThrow(new BadRequestException("caption quá dài")).when(tiktokPosting).initDirectPost(any(), any(), any());
            mvc.perform(withSecret(post(URL)).contentType(JSON).content(valid)).andExpect(status().isUnprocessableEntity());
            doThrow(new SocialAccountNotFoundException(accountId)).when(tiktokPosting).initDirectPost(any(), any(), any());
            mvc.perform(withSecret(post(URL)).contentType(JSON).content(valid)).andExpect(status().isUnprocessableEntity());
        }
    }

    @Nested
    class YouTube {
        private static final String URL = "/api/v1/internal/youtube-posting/{op}";
        private final UUID accountId = UUID.randomUUID();
        private final String base = "{\"kocId\":\"" + kocId + "\",\"accountId\":\"" + accountId + "\"";

        @Test
        void happyCheckVaInitKhongCache() throws Exception {
            mvc.perform(withSecret(post(URL, "check")).contentType(JSON).content(base + "}"))
                    .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                    .andExpect(jsonPath("$.ready").value(true));
            when(youtubePublishing.initiate(eq(kocId), eq(accountId), any(), eq(1024L))).thenReturn("https://upload.test/s");
            mvc.perform(withSecret(post(URL, "init")).contentType(JSON).content(base
                            + ",\"size\":1024,\"settings\":{\"title\":\"t\",\"privacy\":\"private\",\"consent\":true}}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.sessionUrl").value("https://upload.test/s"));
        }

        @Test
        void happyChunkBase64() throws Exception {
            when(youtubePublishing.upload(any(), any(), any(), anyLong(), anyLong(), any()))
                    .thenReturn(new YouTubePublishingPort.Progress(3, null));
            mvc.perform(withSecret(post(URL, "chunk")).contentType(JSON)
                            .content(base + ",\"sessionUrl\":\"https://upload.test/s\",\"size\":3,\"offset\":0,\"chunk\":\"AQID\"}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.offset").value(3));
        }

        @ParameterizedTest
        @ValueSource(strings = {"delete", "CHECK", "unknown"})
        void thaoTacKhongHopLeThi400Req003(String op) throws Exception {
            mvc.perform(withSecret(post(URL, op)).contentType(JSON).content(base + "}")).andExpectAll(badRequest("REQ_003"));
        }

        @ParameterizedTest
        @ValueSource(strings = {"{}", "{\"kocId\":null,\"accountId\":null}", "{\"accountId\":\"00000000-0000-0000-0000-000000000001\"}"})
        void thieuKocIdHoacAccountIdThi400Req003(String body) throws Exception {
            mvc.perform(withSecret(post(URL, "check")).contentType(JSON).content(body)).andExpectAll(badRequest("REQ_003"));
            verifyNoInteractions(youtubePublishing);
        }

        @ParameterizedTest
        @ValueSource(strings = {",\"size\":\"abc\"}", ",\"size\":1.5e400}", ",\"offset\":\"x\"}", ",\"chunk\":\"!!!\"}",
                ",\"size\":99999999999999999999}", ",\"settings\":\"text\"}"})
        void sanKieuHoacTranSoThi400Req002(String tail) throws Exception {
            mvc.perform(withSecret(post(URL, "chunk")).contentType(JSON).content(base + tail)).andExpectAll(badRequest("REQ_002"));
            verifyNoInteractions(youtubePublishing);
        }

        @Test
        void khongBodyThi400() throws Exception {
            mvc.perform(withSecret(post(URL, "check")).contentType(JSON)).andExpectAll(badRequest("REQ_002"));
        }

        @Test
        void loiYouTubeMapSang429Hoac422() throws Exception {
            doThrow(new YouTubePublishingPort.Failure("QUOTA_EXCEEDED")).when(youtubePublishing).check(kocId, accountId);
            mvc.perform(withSecret(post(URL, "check")).contentType(JSON).content(base + "}"))
                    .andExpect(status().isTooManyRequests()).andExpect(header().string("X-YouTube-Error", "QUOTA_EXCEEDED"));
            doThrow(new YouTubePublishingPort.Failure("RATE_LIMIT")).when(youtubePublishing).check(kocId, accountId);
            mvc.perform(withSecret(post(URL, "check")).contentType(JSON).content(base + "}")).andExpect(status().isTooManyRequests());
            doThrow(new YouTubePublishingPort.Failure("INVALID_SETTINGS")).when(youtubePublishing).check(kocId, accountId);
            mvc.perform(withSecret(post(URL, "check")).contentType(JSON).content(base + "}"))
                    .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("INVALID_SETTINGS"));
        }

        @Test
        void analyticsTruyenNgayNguyenVanXuongService() throws Exception {
            mvc.perform(withSecret(post(URL, "analytics")).contentType(JSON)
                            .content(base + ",\"videoId\":\"v1\",\"startDate\":\"2027-01-01\",\"endDate\":\"2027-01-07\"}"))
                    .andExpect(status().isOk());
            verify(youtubePublishing).analytics(kocId, accountId, "v1", "2027-01-01", "2027-01-07");
            verify(youtubePublishing, never()).status(any(), any(), isNull());
        }
    }
}
