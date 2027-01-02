package com.influencer.koc.api.web.request;

import com.influencer.koc.core.application.port.in.ManageKocProfileUseCase;
import com.influencer.koc.core.application.port.in.PageResult;
import com.influencer.koc.core.domain.exception.KocProfileAlreadyExistsException;
import com.influencer.koc.core.domain.exception.KocProfileNotFoundException;
import com.influencer.koc.core.domain.model.KocProfile;
import com.influencer.koc.core.domain.model.PlatformType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** /api/v1/koc-profiles — tạo/sửa/xem/xoá/tìm hồ sơ KOC. */
class KocProfileRequestTest extends ApiWebMvcTestBase {

    private static final String BASE = "/api/v1/koc-profiles";
    private static final String VALID = """
            {"fullName":"Nguyen Van A","bio":"bio","category":"beauty","location":"HCM",
             "baseRate":1000000,"demographics":"{}","avatarUrl":"https://cdn.test/a.png"}""";

    @BeforeEach
    void stubs() {
        when(profileManagement.create(any(), any())).thenAnswer(inv -> Fixtures.profile(inv.getArgument(0)));
        when(profileManagement.updateMine(any(), any())).thenAnswer(inv -> Fixtures.profile(inv.getArgument(0)));
    }

    @Nested
    class Create {
        @Test
        void happyKocTaoHoSo201VaTraShapeChinh() throws Exception {
            UUID user = UUID.randomUUID();
            mvc.perform(post(BASE).with(koc(user)).contentType(JSON).content(VALID))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.id").isNotEmpty())
                    .andExpect(jsonPath("$.userId").value(user.toString()))
                    .andExpect(jsonPath("$.kycStatus").value("NOT_STARTED"))
                    .andExpect(jsonPath("$.socialAccounts").isArray());
            var cmd = ArgumentCaptor.forClass(ManageKocProfileUseCase.CreateCommand.class);
            verify(profileManagement).create(eq(user), cmd.capture());
            assertThat(cmd.getValue().fullName()).isEqualTo("Nguyen Van A");
            assertThat(cmd.getValue().baseRate()).isEqualByComparingTo("1000000");
        }

        @Test
        void happyAdminCungTaoDuoc() throws Exception {
            mvc.perform(post(BASE).with(admin()).contentType(JSON).content(VALID)).andExpect(status().isCreated());
        }

        @Test
        void happyChiCoFullNameCacFieldKhacBoTrong() throws Exception {
            mvc.perform(post(BASE).with(koc()).contentType(JSON).content("{\"fullName\":\"A\"}"))
                    .andExpect(status().isCreated());
        }

        @Test
        void happyAvatarUrlRongDuocChapNhan() throws Exception {
            mvc.perform(post(BASE).with(koc()).contentType(JSON).content("{\"fullName\":\"A\",\"avatarUrl\":\"\"}"))
                    .andExpect(status().isCreated());
        }

        @Test
        void khongTokenThi401() throws Exception {
            mvc.perform(post(BASE).contentType(JSON).content(VALID)).andExpect(status().isUnauthorized());
            verifyNoInteractions(profileManagement);
        }

        @Test
        void tokenRacThi401() throws Exception {
            mvc.perform(post(BASE).header("Authorization", "Bearer not-a-jwt").contentType(JSON).content(VALID))
                    .andExpect(status().isUnauthorized());
        }

        @ParameterizedTest
        @ValueSource(strings = {"business", "moderator", "unknown"})
        void saiRoleThi403(String role) throws Exception {
            mvc.perform(post(BASE).with(as(role, UUID.randomUUID())).contentType(JSON).content(VALID))
                    .andExpectAll(forbidden());
            verifyNoInteractions(profileManagement);
        }

        @Test
        void khongCoBodyThi400Req002() throws Exception {
            mvc.perform(post(BASE).with(koc()).contentType(JSON)).andExpectAll(badRequest("REQ_002"));
        }

        @ParameterizedTest
        @ValueSource(strings = {"{", "{\"fullName\":}", "not json", "[]", "\"chuoi\"",
                "{\"fullName\":{\"a\":1}}", "{\"fullName\":[\"a\"]}",
                "{\"fullName\":\"A\",\"baseRate\":\"abc\"}", "{\"fullName\":\"A\",\"baseRate\":true}",
                "{\"fullName\":\"A\",\"baseRate\":{}}", "{\"fullName\":\"A\",\"baseRate\":\"1.2.3\"}"})
        void jsonHongHoacSaiKieuThi400Req002(String body) throws Exception {
            mvc.perform(post(BASE).with(koc()).contentType(JSON).content(body)).andExpectAll(badRequest("REQ_002"));
            verifyNoInteractions(profileManagement);
        }

        /** Số/boolean vào field String → 400 REQ_002, không tự đổi 123 thành "123". */
        @ParameterizedTest
        @ValueSource(strings = {"{\"fullName\":123}", "{\"fullName\":1.5}", "{\"fullName\":true}",
                "{\"fullName\":\"A\",\"bio\":false}", "{\"fullName\":\"A\",\"demographics\":0}"})
        void soHoacBoolVaoFieldChuoiThi400Req002(String body) throws Exception {
            mvc.perform(post(BASE).with(koc()).contentType(JSON).content(body)).andExpectAll(badRequest("REQ_002"));
            verifyNoInteractions(profileManagement);
        }

        @ParameterizedTest
        @ValueSource(strings = {"{}", "{\"fullName\":null}", "{\"fullName\":\"\"}", "{\"fullName\":\"   \"}",
                "{\"bio\":\"chi co bio\"}"})
        void thieuFullNameThi400Req001(String body) throws Exception {
            mvc.perform(post(BASE).with(koc()).contentType(JSON).content(body))
                    .andExpectAll(badRequest("REQ_001"))
                    .andExpect(jsonPath("$.errors.fullName").isNotEmpty());
            verifyNoInteractions(profileManagement);
        }

        @Test
        void fullNameDung255KyTuThiHopLe() throws Exception {
            mvc.perform(post(BASE).with(koc()).contentType(JSON)
                            .content("{\"fullName\":\"" + "a".repeat(255) + "\"}"))
                    .andExpect(status().isCreated());
        }

        @ParameterizedTest
        @ValueSource(strings = {"fullName", "category", "location"})
        void chuoiVuot255KyTuThi400(String field) throws Exception {
            String body = "{\"fullName\":\"A\",\"" + field + "\":\"" + "a".repeat(256) + "\"}";
            mvc.perform(post(BASE).with(koc()).contentType(JSON).content(body))
                    .andExpectAll(badRequest("REQ_001"))
                    .andExpect(jsonPath("$.errors." + field).isNotEmpty());
        }

        @Test
        void avatarUrlVuot500KyTuThi400() throws Exception {
            String url = "https://x.test/" + "a".repeat(490);
            mvc.perform(post(BASE).with(koc()).contentType(JSON)
                            .content("{\"fullName\":\"A\",\"avatarUrl\":\"" + url + "\"}"))
                    .andExpectAll(badRequest("REQ_001"))
                    .andExpect(jsonPath("$.errors.avatarUrl").isNotEmpty());
        }

        @ParameterizedTest
        @ValueSource(strings = {"ftp://cdn.test/a.png", "javascript:alert(1)", "www.cdn.test/a.png", "https://",
                "   ", "data:image/png;base64,AAAA"})
        void avatarUrlSaiDinhDangThi400(String url) throws Exception {
            mvc.perform(post(BASE).with(koc()).contentType(JSON)
                            .content("{\"fullName\":\"A\",\"avatarUrl\":\"" + url + "\"}"))
                    .andExpectAll(badRequest("REQ_001"))
                    .andExpect(jsonPath("$.errors.avatarUrl").isNotEmpty());
        }

        @Test
        void hoSoDaTonTaiThi409Koc003() throws Exception {
            doThrow(new KocProfileAlreadyExistsException()).when(profileManagement).create(any(), any());
            mvc.perform(post(BASE).with(koc()).contentType(JSON).content(VALID)).andExpectAll(error(409, "KOC_003"));
        }

        @ParameterizedTest
        @ValueSource(strings = {"-1", "-0.01"})
        void baseRateAmPhaiBiTuChoi(String rate) throws Exception {
            mvc.perform(post(BASE).with(koc()).contentType(JSON).content("{\"fullName\":\"A\",\"baseRate\":" + rate + "}"))
                    .andExpectAll(badRequest("REQ_001"))
                    .andExpect(jsonPath("$.errors.baseRate").isNotEmpty());
            mvc.perform(put(BASE + "/mine").with(koc()).contentType(JSON).content("{\"baseRate\":" + rate + "}"))
                    .andExpectAll(badRequest("REQ_001"))
                    .andExpect(jsonPath("$.errors.baseRate").isNotEmpty());
            verify(profileManagement, never()).create(any(), any());
        }

        @Test
        void baseRateBang0ThiHopLe() throws Exception {
            mvc.perform(post(BASE).with(koc()).contentType(JSON).content("{\"fullName\":\"A\",\"baseRate\":0}"))
                    .andExpect(status().isCreated());
        }

        @Test
        void contentTypeKhongPhaiJsonThi415() throws Exception {
            mvc.perform(post(BASE).with(koc()).contentType(MediaType.TEXT_PLAIN).content(VALID))
                    .andExpectAll(error(415, "REQ_006"));
        }

        @Test
        void saiMethodThi405() throws Exception {
            mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch(BASE).with(koc())
                    .contentType(JSON).content(VALID)).andExpectAll(error(405, "REQ_005"))
                    .andExpect(header().exists("Allow"));
        }

        @Test
        void duongDanKhongTonTaiThi404Req007() throws Exception {
            mvc.perform(get(BASE + "/khong-co/duong/dan").with(koc())).andExpectAll(error(404, "REQ_007"));
        }
    }

    @Nested
    class GetAndUpdateMine {
        @Test
        void happyGetMine() throws Exception {
            UUID user = UUID.randomUUID();
            when(kocQuery.getMine(user)).thenReturn(Fixtures.profile(user));
            mvc.perform(get(BASE + "/mine").with(koc(user)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.userId").value(user.toString()))
                    .andExpect(jsonPath("$.avatarUrl").value("https://cdn.test/a.png"));
        }

        @Test
        void getMineChuaCoHoSoThi404() throws Exception {
            when(kocQuery.getMine(any())).thenThrow(new KocProfileNotFoundException("Chưa có hồ sơ KOC"));
            mvc.perform(get(BASE + "/mine").with(koc())).andExpectAll(notFound("KOC_001"));
        }

        @Test
        void getMineKhongToken401SaiRole403() throws Exception {
            mvc.perform(get(BASE + "/mine")).andExpect(status().isUnauthorized());
            mvc.perform(get(BASE + "/mine").with(business())).andExpectAll(forbidden());
        }

        @Test
        void kycServiceLoiThiVanTraHoSoVoiUnavailable() throws Exception {
            UUID user = UUID.randomUUID();
            when(kocQuery.getMine(user)).thenReturn(Fixtures.profile(user));
            when(kycGateway.getRecord(any())).thenThrow(new IllegalStateException("kyc down"));
            mvc.perform(get(BASE + "/mine").with(koc(user)))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.kycStatus").value("UNAVAILABLE"));
        }

        @Test
        void happyPutMineBodyRongLaPatchKhongDoi() throws Exception {
            mvc.perform(put(BASE + "/mine").with(koc()).contentType(JSON).content("{}")).andExpect(status().isOk());
            verify(profileManagement).updateMine(any(), eq(new ManageKocProfileUseCase.UpdateCommand(
                    null, null, null, null, null, null, null)));
        }

        @Test
        void happyPutMineDayDu() throws Exception {
            mvc.perform(put(BASE + "/mine").with(koc()).contentType(JSON).content(VALID)).andExpect(status().isOk());
        }

        @Test
        void putMineKhongBodyHoacJsonHongThi400() throws Exception {
            mvc.perform(put(BASE + "/mine").with(koc()).contentType(JSON)).andExpectAll(badRequest("REQ_002"));
            mvc.perform(put(BASE + "/mine").with(koc()).contentType(JSON).content("{\"baseRate\":\"x\"}"))
                    .andExpectAll(badRequest("REQ_002"));
        }

        @ParameterizedTest
        @ValueSource(strings = {"fullName", "category", "location"})
        void putMineChuoiQuaDaiThi400(String field) throws Exception {
            mvc.perform(put(BASE + "/mine").with(koc()).contentType(JSON)
                            .content("{\"" + field + "\":\"" + "x".repeat(256) + "\"}"))
                    .andExpectAll(badRequest("REQ_001")).andExpect(jsonPath("$.errors." + field).isNotEmpty());
            verify(profileManagement, never()).updateMine(any(), any());
        }

        @Test
        void putMineAvatarSaiThi400() throws Exception {
            mvc.perform(put(BASE + "/mine").with(koc()).contentType(JSON).content("{\"avatarUrl\":\"abc\"}"))
                    .andExpectAll(badRequest("REQ_001"));
        }

        @Test
        void putMineChuaCoHoSoThi404() throws Exception {
            doThrow(new KocProfileNotFoundException("x")).when(profileManagement).updateMine(any(), any());
            mvc.perform(put(BASE + "/mine").with(koc()).contentType(JSON).content("{}"))
                    .andExpectAll(notFound("KOC_001"));
        }

        @Test
        void putMineSaiRole403() throws Exception {
            mvc.perform(put(BASE + "/mine").with(moderator()).contentType(JSON).content("{}")).andExpectAll(forbidden());
        }
    }

    @Nested
    class ById {
        @Test
        void happyBusinessXemKhongThayAvatar() throws Exception {
            UUID id = UUID.randomUUID();
            when(kocQuery.getById(id)).thenReturn(Fixtures.profile(id, UUID.randomUUID()));
            mvc.perform(get(BASE + "/{id}", id).with(business()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(id.toString()))
                    .andExpect(jsonPath("$.avatarUrl").doesNotExist());
        }

        @Test
        void happyAdminThayAvatar() throws Exception {
            UUID id = UUID.randomUUID();
            when(kocQuery.getById(id)).thenReturn(Fixtures.profile(id, UUID.randomUUID()));
            mvc.perform(get(BASE + "/{id}", id).with(admin()))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.avatarUrl").value("https://cdn.test/a.png"));
        }

        @ParameterizedTest
        @ValueSource(strings = {"abc", "123", "00000000-0000-0000-0000", "zzzzzzzz-zzzz-zzzz-zzzz-zzzzzzzzzzzz"})
        void uuidSaiTrenPathThi400(String bad) throws Exception {
            mvc.perform(get(BASE + "/{id}", bad).with(business())).andExpectAll(badRequest("REQ_002"));
            mvc.perform(get(BASE + "/{id}/code", bad).with(admin())).andExpectAll(badRequest("REQ_002"));
            mvc.perform(delete(BASE + "/{id}", bad).with(admin())).andExpectAll(badRequest("REQ_002"));
        }

        @Test
        void khongTimThayThi404() throws Exception {
            when(kocQuery.getById(any())).thenThrow(new KocProfileNotFoundException("x"));
            mvc.perform(get(BASE + "/{id}", UUID.randomUUID()).with(business())).andExpectAll(notFound("KOC_001"));
        }

        @Test
        void kocXemHoSoNguoiKhacThi403() throws Exception {
            mvc.perform(get(BASE + "/{id}", UUID.randomUUID()).with(koc())).andExpectAll(forbidden());
            mvc.perform(get(BASE + "/{id}", UUID.randomUUID())).andExpect(status().isUnauthorized());
        }

        @Test
        void getCodeAdminModeratorOkBusiness403() throws Exception {
            UUID id = UUID.randomUUID();
            when(kocQuery.getCodeById(id)).thenReturn(Optional.of("KOC-ABC"));
            mvc.perform(get(BASE + "/{id}/code", id).with(moderator()))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.code").value("KOC-ABC"));
            mvc.perform(get(BASE + "/{id}/code", UUID.randomUUID()).with(admin()))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.code").doesNotExist());
            mvc.perform(get(BASE + "/{id}/code", id).with(business())).andExpectAll(forbidden());
        }

        @Test
        void getIdByCode() throws Exception {
            UUID id = UUID.randomUUID();
            when(kocQuery.getIdByCode("KOC-ABC")).thenReturn(id);
            when(kocQuery.getIdByCode("KHONG-CO")).thenThrow(new KocProfileNotFoundException("code"));
            mvc.perform(get(BASE + "/by-code/{code}", "KOC-ABC").with(admin()))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id.toString()));
            mvc.perform(get(BASE + "/by-code/{code}", "KHONG-CO").with(moderator())).andExpectAll(notFound("KOC_001"));
            mvc.perform(get(BASE + "/by-code/{code}", "KOC-ABC").with(koc())).andExpectAll(forbidden());
        }

        @Test
        void deleteChiAdmin() throws Exception {
            UUID id = UUID.randomUUID();
            mvc.perform(delete(BASE + "/{id}", id).with(admin())).andExpect(status().isNoContent());
            verify(profileManagement).delete(id);
            mvc.perform(delete(BASE + "/{id}", id).with(koc())).andExpectAll(forbidden());
            mvc.perform(delete(BASE + "/{id}", id).with(business())).andExpectAll(forbidden());
        }

        @Test
        void deleteKhongTonTaiThi404() throws Exception {
            doThrow(new KocProfileNotFoundException("x")).when(profileManagement).delete(any());
            mvc.perform(delete(BASE + "/{id}", UUID.randomUUID()).with(admin())).andExpectAll(notFound("KOC_001"));
        }
    }

    @Nested
    class SearchAndRandom {
        @BeforeEach
        void stubSearch() {
            when(kocQuery.search(any(), anyInt(), anyInt()))
                    .thenAnswer(inv -> new PageResult<KocProfile>(List.of(Fixtures.profile(UUID.randomUUID())),
                            inv.getArgument(1), inv.getArgument(2), 1));
            when(kocQuery.random(any(), anyInt())).thenReturn(List.of(Fixtures.profile(UUID.randomUUID())));
        }

        @Test
        void happyMacDinhPage0Size20() throws Exception {
            mvc.perform(get(BASE + "/search").with(business()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content.length()").value(1))
                    .andExpect(jsonPath("$.content[0].avatarUrl").doesNotExist())
                    .andExpect(jsonPath("$.totalElements").value(1));
            verify(kocQuery).search(any(), eq(0), eq(20));
        }

        @Test
        void happyDayDuBoLoc() throws Exception {
            mvc.perform(get(BASE + "/search").with(admin())
                            .param("code", "KOC").param("category", "beauty").param("platform", "TIKTOK")
                            .param("minFollowers", "0").param("maxFollowers", "2147483647")
                            .param("minEngagementRate", "1.5").param("location", "HCM")
                            .param("maxBaseRate", "1000000.50").param("demographicsKey", "age")
                            .param("demographicsValue", "18-24").param("minReputation", "0")
                            .param("verifiedOnly", "true").param("page", "2").param("size", "5"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content[0].avatarUrl").value("https://cdn.test/a.png"));
            var criteria = ArgumentCaptor.forClass(com.influencer.koc.core.application.port.in.KocSearchCriteria.class);
            verify(kocQuery).search(criteria.capture(), eq(2), eq(5));
            assertThat(criteria.getValue().platform()).isEqualTo(PlatformType.TIKTOK);
            assertThat(criteria.getValue().maxFollowers()).isEqualTo(Integer.MAX_VALUE);
            assertThat(criteria.getValue().maxBaseRate()).isEqualByComparingTo(new BigDecimal("1000000.50"));
        }

        @ParameterizedTest
        @ValueSource(strings = {"platform=SNAPCHAT", "platform=tiktok_x", "minFollowers=abc", "minFollowers=2147483648",
                "maxFollowers=1.5", "minEngagementRate=1,5", "minEngagementRate=abc", "maxBaseRate=1e", "minReputation=x",
                "verifiedOnly=maybe", "page=abc", "size=1.5", "page=99999999999"})
        void queryParamSaiKieuThi400(String query) throws Exception {
            mvc.perform(get(BASE + "/search?" + query).with(business())).andExpectAll(badRequest("REQ_002"));
            mvc.perform(get(BASE + "/random?" + query.replace("page=", "limit=").replace("size=", "limit="))
                    .with(business())).andExpectAll(badRequest("REQ_002"));
        }

        @ParameterizedTest
        @ValueSource(strings = {"page=-1", "size=0", "size=-5"})
        void phanTrangAmHoac0Thi400(String query) throws Exception {
            mvc.perform(get(BASE + "/search?" + query).with(business())).andExpectAll(badRequest("REQ_003"));
            verify(kocQuery, never()).search(any(), anyInt(), anyInt());
        }

        @Test
        void phanTrangBienHopLe() throws Exception {
            mvc.perform(get(BASE + "/search?page=0&size=1").with(business())).andExpect(status().isOk());
            verify(kocQuery).search(any(), eq(0), eq(1));
        }

        @Test
        void searchSaiRoleThi403VaKhongToken401() throws Exception {
            mvc.perform(get(BASE + "/search").with(koc())).andExpectAll(forbidden());
            mvc.perform(get(BASE + "/random").with(moderator())).andExpectAll(forbidden());
            mvc.perform(get(BASE + "/search")).andExpect(status().isUnauthorized());
        }

        @ParameterizedTest
        @ValueSource(ints = {-1, 0, 1, 50, 51, 1000})
        void randomLimitChuyenNguyenXuongServiceDeKepBien(int limit) throws Exception {
            mvc.perform(get(BASE + "/random").with(business()).param("limit", String.valueOf(limit)))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
            verify(kocQuery).random(any(), eq(limit));
        }

        @Test
        void randomMacDinhLimit10() throws Exception {
            mvc.perform(get(BASE + "/random").with(business())).andExpect(status().isOk());
            verify(kocQuery).random(any(), eq(10));
        }
    }
}
