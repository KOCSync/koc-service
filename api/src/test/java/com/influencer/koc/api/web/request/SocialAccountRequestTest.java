package com.influencer.koc.api.web.request;

import com.influencer.koc.core.application.port.in.ManageSocialAccountUseCase;
import com.influencer.koc.core.application.port.out.PlatformApiPort;
import com.influencer.koc.core.application.port.out.TikTokPostingPort;
import com.influencer.koc.core.domain.exception.BadRequestException;
import com.influencer.koc.core.domain.exception.KocProfileNotFoundException;
import com.influencer.koc.core.domain.exception.OperationNotPermittedException;
import com.influencer.koc.core.domain.exception.SocialAccountAlreadyLinkedException;
import com.influencer.koc.core.domain.exception.SocialAccountNotFoundException;
import com.influencer.koc.core.domain.exception.SocialVerificationException;
import com.influencer.koc.core.domain.model.PlatformType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** /api/v1/social-accounts, /api/v1/social-platforms, /api/v1/social-accounts/{id}/tiktok/posting. */
class SocialAccountRequestTest extends ApiWebMvcTestBase {

    private static final String BASE = "/api/v1/social-accounts";
    private final UUID user = UUID.randomUUID();
    private final UUID kocId = UUID.randomUUID();
    private final UUID accountId = UUID.randomUUID();

    @BeforeEach
    void stubs() {
        when(kocQuery.getMine(user)).thenReturn(Fixtures.profile(kocId, user));
        when(socialUseCase.create(any(), any())).thenAnswer(inv ->
                Fixtures.account(accountId, inv.getArgument(0), ((ManageSocialAccountUseCase.CreateCommand) inv.getArgument(1)).platform()));
        when(socialUseCase.update(any(), any(), any(), anyBoolean())).thenAnswer(inv ->
                Fixtures.account(inv.getArgument(0), kocId, PlatformType.TIKTOK));
    }

    @Nested
    class Create {
        @ParameterizedTest
        @EnumSource(PlatformType.class)
        void happyKocTaoChoMinhTheoTungPlatform(PlatformType platform) throws Exception {
            mvc.perform(post(BASE).with(koc(user)).contentType(JSON)
                            .content("{\"platform\":\"" + platform + "\",\"handle\":\"koc_a\"}"))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.kocId").value(kocId.toString()))
                    .andExpect(jsonPath("$.platform").value(platform.name()));
            verify(socialUseCase).create(kocId, new ManageSocialAccountUseCase.CreateCommand(platform, "koc_a"));
        }

        @Test
        void happyAdminTaoHoKemKocId() throws Exception {
            UUID target = UUID.randomUUID();
            mvc.perform(post(BASE).with(admin()).param("kocId", target.toString()).contentType(JSON)
                            .content("{\"platform\":\"TIKTOK\",\"handle\":\"a\"}"))
                    .andExpect(status().isCreated()).andExpect(jsonPath("$.kocId").value(target.toString()));
        }

        @Test
        void adminThieuKocIdThi400Req003() throws Exception {
            mvc.perform(post(BASE).with(admin()).contentType(JSON).content("{\"platform\":\"TIKTOK\",\"handle\":\"a\"}"))
                    .andExpectAll(badRequest("REQ_003"));
            verifyNoInteractions(socialUseCase);
        }

        @ParameterizedTest
        @ValueSource(strings = {"abc", "1", "not-a-uuid"})
        void kocIdSaiDinhDangThi400Req002(String bad) throws Exception {
            mvc.perform(post(BASE).with(admin()).param("kocId", bad).contentType(JSON)
                            .content("{\"platform\":\"TIKTOK\",\"handle\":\"a\"}"))
                    .andExpectAll(badRequest("REQ_002"));
        }

        @ParameterizedTest
        @ValueSource(strings = {"{}", "{\"handle\":\"a\"}", "{\"platform\":null,\"handle\":\"a\"}"})
        void thieuPlatformThi400Req001(String body) throws Exception {
            mvc.perform(post(BASE).with(koc(user)).contentType(JSON).content(body))
                    .andExpectAll(badRequest("REQ_001")).andExpect(jsonPath("$.errors.platform").isNotEmpty());
        }

        @ParameterizedTest
        @ValueSource(strings = {"{\"platform\":\"TIKTOK\"}", "{\"platform\":\"TIKTOK\",\"handle\":null}",
                "{\"platform\":\"TIKTOK\",\"handle\":\"\"}", "{\"platform\":\"TIKTOK\",\"handle\":\"   \"}"})
        void thieuHandleThi400Req001(String body) throws Exception {
            mvc.perform(post(BASE).with(koc(user)).contentType(JSON).content(body))
                    .andExpectAll(badRequest("REQ_001")).andExpect(jsonPath("$.errors.handle").isNotEmpty());
            verifyNoInteractions(socialUseCase);
        }

        @ParameterizedTest
        @ValueSource(strings = {"{\"platform\":\"SNAPCHAT\",\"handle\":\"a\"}", "{\"platform\":\"tiktok\",\"handle\":\"a\"}",
                "{\"platform\":99,\"handle\":\"a\"}",
                "{\"platform\":[\"TIKTOK\"],\"handle\":\"a\"}", "{\"platform\":\"TIKTOK\",\"handle\":{}}", "{", "[]"})
        void enumKhongTonTaiHoacSaiKieuThi400Req002(String body) throws Exception {
            mvc.perform(post(BASE).with(koc(user)).contentType(JSON).content(body)).andExpectAll(badRequest("REQ_002"));
            verifyNoInteractions(socialUseCase);
        }

        @Test
        void platformDangSoThi400() throws Exception {
            mvc.perform(post(BASE).with(koc(user)).contentType(JSON).content("{\"platform\":1,\"handle\":\"a\"}"))
                    .andExpectAll(badRequest("REQ_002"));
            mvc.perform(post(BASE).with(koc(user)).contentType(JSON).content("{\"platform\":0,\"handle\":\"a\"}"))
                    .andExpectAll(badRequest("REQ_002"));
            verifyNoInteractions(socialUseCase);
        }

        @Test
        void khongBodyThi400() throws Exception {
            mvc.perform(post(BASE).with(koc(user)).contentType(JSON)).andExpectAll(badRequest("REQ_002"));
        }

        @Test
        void platformBiTatThi403() throws Exception {
            doThrow(new OperationNotPermittedException("Platform đang bị tắt: TIKTOK")).when(socialUseCase).create(any(), any());
            mvc.perform(post(BASE).with(koc(user)).contentType(JSON).content("{\"platform\":\"TIKTOK\",\"handle\":\"a\"}"))
                    .andExpectAll(forbidden());
        }

        @Test
        void daLienKetThi409() throws Exception {
            doThrow(new SocialAccountAlreadyLinkedException()).when(socialUseCase).create(any(), any());
            mvc.perform(post(BASE).with(koc(user)).contentType(JSON).content("{\"platform\":\"TIKTOK\",\"handle\":\"a\"}"))
                    .andExpectAll(error(409, "KOC_003"));
        }

        @Test
        void kocChuaCoHoSoThi404() throws Exception {
            UUID other = UUID.randomUUID();
            when(kocQuery.getMine(other)).thenThrow(new KocProfileNotFoundException("x"));
            mvc.perform(post(BASE).with(koc(other)).contentType(JSON).content("{\"platform\":\"TIKTOK\",\"handle\":\"a\"}"))
                    .andExpectAll(notFound("KOC_001"));
        }

        @Test
        void quyen() throws Exception {
            String ok = "{\"platform\":\"TIKTOK\",\"handle\":\"a\"}";
            mvc.perform(post(BASE).contentType(JSON).content(ok)).andExpect(status().isUnauthorized());
            mvc.perform(post(BASE).with(business()).contentType(JSON).content(ok)).andExpectAll(forbidden());
            mvc.perform(post(BASE).with(moderator()).contentType(JSON).content(ok)).andExpectAll(forbidden());
        }
    }

    @Nested
    class UpdateDeleteVerify {
        @Test
        void getMine() throws Exception {
            when(socialQuery.listByKocId(kocId)).thenReturn(List.of(Fixtures.account(accountId, kocId, PlatformType.YOUTUBE)));
            mvc.perform(get(BASE + "/mine").with(koc(user)))
                    .andExpect(status().isOk()).andExpect(jsonPath("$[0].platform").value("YOUTUBE"));
            mvc.perform(get(BASE + "/mine").with(business())).andExpectAll(forbidden());
        }

        @Test
        void happyUpdateHandleCuaKoc() throws Exception {
            mvc.perform(put(BASE + "/{id}", accountId).with(koc(user)).contentType(JSON).content("{\"handle\":\"moi\"}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(accountId.toString()));
            verify(socialUseCase).update(accountId, kocId, new ManageSocialAccountUseCase.UpdateCommand("moi"), false);
        }

        @Test
        void happyAdminUpdateKhongCanHoSo() throws Exception {
            mvc.perform(put(BASE + "/{id}", accountId).with(admin()).contentType(JSON).content("{}"))
                    .andExpect(status().isOk());
            verify(socialUseCase).update(eq(accountId), isNull(), eq(new ManageSocialAccountUseCase.UpdateCommand(null)), eq(true));
        }

        @ParameterizedTest
        @ValueSource(strings = {"abc", "123"})
        void uuidSaiThi400(String bad) throws Exception {
            mvc.perform(put(BASE + "/{id}", bad).with(koc(user)).contentType(JSON).content("{}")).andExpectAll(badRequest("REQ_002"));
            mvc.perform(delete(BASE + "/{id}", bad).with(koc(user))).andExpectAll(badRequest("REQ_002"));
            mvc.perform(patch(BASE + "/{id}/verify", bad).with(admin())).andExpectAll(badRequest("REQ_002"));
            mvc.perform(post(BASE + "/{id}/reverify", bad).with(admin())).andExpectAll(badRequest("REQ_002"));
            mvc.perform(get(BASE + "/{id}/tiktok/videos", bad).with(koc(user))).andExpectAll(badRequest("REQ_002"));
        }

        @Test
        void updateJsonHongHoacKhongBodyThi400() throws Exception {
            mvc.perform(put(BASE + "/{id}", accountId).with(koc(user)).contentType(JSON)).andExpectAll(badRequest("REQ_002"));
            mvc.perform(put(BASE + "/{id}", accountId).with(koc(user)).contentType(JSON).content("{\"handle\":[1]}"))
                    .andExpectAll(badRequest("REQ_002"));
        }

        @Test
        void updateKhongTimThayThi404VaKhongPhaiChuThi403() throws Exception {
            doThrow(new SocialAccountNotFoundException(accountId)).when(socialUseCase).update(any(), any(), any(), anyBoolean());
            mvc.perform(put(BASE + "/{id}", accountId).with(koc(user)).contentType(JSON).content("{}"))
                    .andExpectAll(notFound("KOC_004"));
            doThrow(new OperationNotPermittedException("Chỉ chủ tài khoản")).when(socialUseCase).update(any(), any(), any(), anyBoolean());
            mvc.perform(put(BASE + "/{id}", accountId).with(koc(user)).contentType(JSON).content("{}"))
                    .andExpectAll(forbidden());
        }

        @Test
        void delete204VaLoi() throws Exception {
            mvc.perform(delete(BASE + "/{id}", accountId).with(koc(user))).andExpect(status().isNoContent());
            verify(socialUseCase).delete(accountId, kocId, false);
            doThrow(new SocialAccountNotFoundException(accountId)).when(socialUseCase).delete(any(), any(), anyBoolean());
            mvc.perform(delete(BASE + "/{id}", accountId).with(admin())).andExpectAll(notFound("KOC_004"));
            mvc.perform(delete(BASE + "/{id}", accountId).with(business())).andExpectAll(forbidden());
        }

        @Test
        void verifyVaReverifyChiAdmin() throws Exception {
            when(socialUseCase.verify(accountId)).thenReturn(Fixtures.account(accountId, kocId, PlatformType.TIKTOK));
            when(reverifyUseCase.reverify(accountId)).thenReturn(Fixtures.account(accountId, kocId, PlatformType.TIKTOK));
            mvc.perform(patch(BASE + "/{id}/verify", accountId).with(admin())).andExpect(status().isOk());
            mvc.perform(post(BASE + "/{id}/reverify", accountId).with(admin())).andExpect(status().isOk());
            mvc.perform(patch(BASE + "/{id}/verify", accountId).with(koc(user))).andExpectAll(forbidden());
            mvc.perform(post(BASE + "/{id}/reverify", accountId).with(koc(user))).andExpectAll(forbidden());
        }

        @Test
        void verifyKhongDatThi422() throws Exception {
            when(socialUseCase.verify(accountId)).thenThrow(new SocialVerificationException("Chưa OAuth"));
            mvc.perform(patch(BASE + "/{id}/verify", accountId).with(admin())).andExpectAll(error(422, "KOC_006"));
        }

        @Test
        void tiktokVideosHappyVaMacDinh() throws Exception {
            when(videoQuery.listTikTokVideos(any(), any(), any(), anyInt()))
                    .thenReturn(new PlatformApiPort.VideoPage(List.of(), null, false));
            mvc.perform(get(BASE + "/{id}/tiktok/videos", accountId).with(koc(user)))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.hasMore").value(false));
            verify(videoQuery).listTikTokVideos(kocId, accountId, null, 20);
            mvc.perform(get(BASE + "/{id}/tiktok/videos", accountId).with(koc(user)).param("cursor", "123").param("maxCount", "1"))
                    .andExpect(status().isOk());
            verify(videoQuery).listTikTokVideos(kocId, accountId, 123L, 1);
        }

        @ParameterizedTest
        @ValueSource(strings = {"cursor=abc", "cursor=9223372036854775808", "maxCount=x", "maxCount=1.5",
                "maxCount=2147483648"})
        void tiktokVideosQuerySaiKieuThi400(String query) throws Exception {
            mvc.perform(get(BASE + "/{id}/tiktok/videos?" + query, accountId).with(koc(user)))
                    .andExpectAll(badRequest("REQ_002"));
            verifyNoInteractions(videoQuery);
        }

        @ParameterizedTest
        @ValueSource(strings = {"maxCount=0", "maxCount=21", "maxCount=-1", "cursor=-1"})
        void tiktokVideosNgoaiKhoangThi400Req003(String query) throws Exception {
            doThrow(new BadRequestException("maxCount phải từ 1 đến 20 và cursor không âm"))
                    .when(videoQuery).listTikTokVideos(any(), any(), any(), anyInt());
            mvc.perform(get(BASE + "/{id}/tiktok/videos?" + query, accountId).with(koc(user)))
                    .andExpectAll(badRequest("REQ_003"));
        }

        @Test
        void tiktokVideosChiKoc() throws Exception {
            mvc.perform(get(BASE + "/{id}/tiktok/videos", accountId).with(admin())).andExpectAll(forbidden());
            mvc.perform(get(BASE + "/{id}/tiktok/videos", accountId)).andExpect(status().isUnauthorized());
        }
    }

    @Nested
    class PlatformsAndPostingInfo {
        @Test
        void listPlatformCanTokenNhungMoiRoleDeuDuoc() throws Exception {
            when(platformUseCase.list()).thenReturn(List.of(Fixtures.platform(PlatformType.TIKTOK, true)));
            mvc.perform(get("/api/v1/social-platforms").with(business()))
                    .andExpect(status().isOk()).andExpect(jsonPath("$[0].code").value("TIKTOK"));
            mvc.perform(get("/api/v1/social-platforms")).andExpect(status().isUnauthorized());
        }

        @ParameterizedTest
        @ValueSource(strings = {"tiktok", "TIKTOK", "YouTube"})
        void happyUpdatePlatformKhongPhanBietHoaThuong(String code) throws Exception {
            when(platformUseCase.update(any(), any(), any())).thenReturn(Fixtures.platform(PlatformType.valueOf(code.toUpperCase()), false));
            mvc.perform(patch("/api/v1/social-platforms/{code}", code).with(admin()).contentType(JSON)
                            .content("{\"displayName\":\"X\",\"enabled\":false}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.enabled").value(false));
        }

        @ParameterizedTest
        @ValueSource(strings = {"snapchat", "TIK_TOK", "1"})
        void updatePlatformCodeKhongTonTaiThi400(String code) throws Exception {
            mvc.perform(patch("/api/v1/social-platforms/{code}", code).with(admin()).contentType(JSON).content("{\"enabled\":true}"))
                    .andExpectAll(badRequest("REQ_003"));
            verifyNoInteractions(platformUseCase);
        }

        @Test
        void updatePlatformDisplayNameQua100KyTuThi400() throws Exception {
            mvc.perform(patch("/api/v1/social-platforms/TIKTOK").with(admin()).contentType(JSON)
                            .content("{\"displayName\":\"" + "x".repeat(101) + "\"}"))
                    .andExpectAll(badRequest("REQ_001")).andExpect(jsonPath("$.errors.displayName").isNotEmpty());
        }

        @ParameterizedTest
        @ValueSource(strings = {"{\"enabled\":\"maybe\"}", "{\"verificationSupported\":{}}", "{", "[]"})
        void updatePlatformSaiKieuThi400(String body) throws Exception {
            mvc.perform(patch("/api/v1/social-platforms/TIKTOK").with(admin()).contentType(JSON).content(body))
                    .andExpectAll(badRequest("REQ_002"));
        }

        @Test
        void updatePlatformBodyRongThi400TuDomain() throws Exception {
            when(platformUseCase.update(any(), any(), any()))
                    .thenThrow(new BadRequestException("Phải cung cấp ít nhất một field để cập nhật platform"));
            mvc.perform(patch("/api/v1/social-platforms/TIKTOK").with(admin()).contentType(JSON).content("{}"))
                    .andExpectAll(badRequest("REQ_003"));
        }

        @Test
        void updatePlatformChiAdmin() throws Exception {
            mvc.perform(patch("/api/v1/social-platforms/TIKTOK").with(koc(user)).contentType(JSON).content("{\"enabled\":true}"))
                    .andExpectAll(forbidden());
        }

        @Test
        void tiktokCreatorInfoVaStatus() throws Exception {
            when(tiktokPosting.getCreatorInfo(kocId, accountId)).thenReturn(
                    new TikTokPostingPort.CreatorInfo("u", "n", null, List.of("SELF_ONLY"), false, false, false, 60));
            when(tiktokPosting.getStatus(kocId, accountId, "pub-1"))
                    .thenReturn(new TikTokPostingPort.PostingStatus("PUBLISH_COMPLETE", null, List.of()));
            String base = BASE + "/{accountId}/tiktok/posting";
            mvc.perform(get(base + "/creator-info", accountId).with(koc(user)))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.maxVideoDurationSeconds").value(60));
            mvc.perform(get(base + "/status", accountId).param("publishId", "pub-1").with(koc(user)))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PUBLISH_COMPLETE"));
        }

        @Test
        void tiktokStatusThieuPublishIdThi400() throws Exception {
            mvc.perform(get(BASE + "/{a}/tiktok/posting/status", accountId).with(koc(user))).andExpectAll(badRequest("REQ_002"));
            verifyNoInteractions(tiktokPosting);
        }

        @ParameterizedTest
        @ValueSource(strings = {"", "   "})
        void tiktokStatusPublishIdRongThi400TuService(String publishId) throws Exception {
            when(tiktokPosting.getStatus(any(), any(), any())).thenThrow(new BadRequestException("publishId không hợp lệ"));
            mvc.perform(get(BASE + "/{a}/tiktok/posting/status", accountId).param("publishId", publishId).with(koc(user)))
                    .andExpect(status().isBadRequest());
        }

        @Test
        void tiktokPostingUuidSaiVaQuyen() throws Exception {
            mvc.perform(get(BASE + "/{a}/tiktok/posting/creator-info", "abc").with(koc(user))).andExpectAll(badRequest("REQ_002"));
            mvc.perform(get(BASE + "/{a}/tiktok/posting/creator-info", accountId).with(admin())).andExpectAll(forbidden());
            mvc.perform(get(BASE + "/{a}/tiktok/posting/creator-info", accountId)).andExpect(status().isUnauthorized());
        }
    }
}
