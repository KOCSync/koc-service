package com.influencer.koc.api.web.request;

import com.influencer.koc.core.application.port.in.KycStatusView;
import com.influencer.koc.core.application.port.in.ManageTaxProfileUseCase;
import com.influencer.koc.core.application.port.out.KycGatewayPort;
import com.influencer.koc.core.domain.exception.BadRequestException;
import com.influencer.koc.core.domain.exception.IdentityLinkException;
import com.influencer.koc.core.domain.exception.KocProfileNotFoundException;
import com.influencer.koc.core.domain.exception.KycGatewayException;
import com.influencer.koc.core.domain.exception.TaxProfileNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockMultipartFile;

import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** /api/v1/tax-profiles và /api/v1/koc-profiles/kyc. */
class TaxAndKycRequestTest extends ApiWebMvcTestBase {

    private final UUID user = UUID.randomUUID();
    private final UUID kocId = UUID.randomUUID();

    @BeforeEach
    void stubs() {
        when(kocQuery.getMine(user)).thenReturn(Fixtures.profile(kocId, user));
    }

    @Nested
    class Tax {
        private static final String MINE = "/api/v1/tax-profiles/mine";

        @BeforeEach
        void stubTax() {
            when(taxUseCase.upsertMine(eq(kocId), any())).thenReturn(Fixtures.tax(kocId, "079212345678"));
        }

        @Test
        void happyUpsertVaMaskCccd() throws Exception {
            mvc.perform(put(MINE).with(koc(user)).contentType(JSON)
                            .content("{\"taxCode\":\"0312345678\",\"idNumber\":\"079212345678\",\"taxResident\":true}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.kocId").value(kocId.toString()))
                    .andExpect(jsonPath("$.idNumber").value("0792****78"));
            verify(taxUseCase).upsertMine(kocId,
                    new ManageTaxProfileUseCase.UpsertCommand("0312345678", "079212345678", true));
        }

        @Test
        void happyBodyRongLaPatchGiuNguyen() throws Exception {
            mvc.perform(put(MINE).with(koc(user)).contentType(JSON).content("{}")).andExpect(status().isOk());
            verify(taxUseCase).upsertMine(kocId, new ManageTaxProfileUseCase.UpsertCommand(null, null, null));
        }

        @Test
        void happyAdminCungUpsertDuoc() throws Exception {
            UUID adminUser = UUID.randomUUID();
            when(kocQuery.getMine(adminUser)).thenReturn(Fixtures.profile(kocId, adminUser));
            mvc.perform(put(MINE).with(as("admin", adminUser)).contentType(JSON).content("{}")).andExpect(status().isOk());
        }

        @ParameterizedTest
        @ValueSource(strings = {"{", "[]", "{\"taxResident\":\"maybe\"}", "{\"taxResident\":{}}",
                "{\"taxCode\":{\"a\":1}}", "{\"idNumber\":[\"1\"]}"})
        void jsonHongHoacSaiKieuThi400Req002(String body) throws Exception {
            mvc.perform(put(MINE).with(koc(user)).contentType(JSON).content(body)).andExpectAll(badRequest("REQ_002"));
            verifyNoInteractions(taxUseCase);
        }

        /** MST/CCCD gửi dạng số JSON → 400 (số làm mất số 0 đầu), không tự đổi thành chuỗi. */
        @ParameterizedTest
        @ValueSource(strings = {"{\"taxCode\":3123456789}", "{\"taxCode\":312345678.9}", "{\"taxCode\":true}",
                "{\"idNumber\":79212345678}", "{\"idNumber\":false}"})
        void mstHoacCccdLaSoHoacBoolThi400Req002(String body) throws Exception {
            mvc.perform(put(MINE).with(koc(user)).contentType(JSON).content(body)).andExpectAll(badRequest("REQ_002"));
            verifyNoInteractions(taxUseCase);
        }

        @Test
        void khongBodyThi400Req002() throws Exception {
            mvc.perform(put(MINE).with(koc(user)).contentType(JSON)).andExpectAll(badRequest("REQ_002"));
        }

        @Test
        void cccdLechCccdDaKycThi400Req003() throws Exception {
            doThrow(new BadRequestException("Số CCCD khai báo không khớp CCCD đã xác thực"))
                    .when(taxUseCase).upsertMine(eq(kocId), any());
            mvc.perform(put(MINE).with(koc(user)).contentType(JSON).content("{\"idNumber\":\"079200000000\"}"))
                    .andExpectAll(badRequest("REQ_003"));
        }

        @ParameterizedTest(name = "[{index}] taxCode={0}")
        @ValueSource(strings = {"0312345678", "0312345678-001", "079212345678", "0000000000", "0000000000-000"})
        void taxCodeHopLe10So_10Cong3_12So(String taxCode) throws Exception {
            mvc.perform(put(MINE).with(koc(user)).contentType(JSON).content("{\"taxCode\":\"" + taxCode + "\"}"))
                    .andExpect(status().isOk());
            verify(taxUseCase).upsertMine(kocId, new ManageTaxProfileUseCase.UpsertCommand(taxCode, null, null));
        }

        @ParameterizedTest(name = "[{index}] taxCode={0}")
        @ValueSource(strings = {
                "abc", "123", "031234567", // 9 số
                "03123456789", // 11 số
                "0312345678001", // 13 số liền, thiếu '-'
                "0792123456789", // 13 số
                "0312345678-01", "0312345678-0001", "0312345678-", "-001",
                "0312345678_001", "0312345678 001", "031 234 5678", "03123A5678",
                "0312345678-00a", "079212345678-001", // 12 số + hậu tố
                "\uFF10\uFF13\uFF11\uFF12\uFF13\uFF14\uFF15\uFF16\uFF17\uFF18", // chữ số full-width
                "+312345678", "-312345678"})
        void taxCodeSaiDinhDangThi400Req001(String taxCode) throws Exception {
            mvc.perform(put(MINE).with(koc(user)).contentType(JSON).content("{\"taxCode\":\"" + taxCode + "\"}"))
                    .andExpectAll(badRequest("REQ_001"))
                    .andExpect(jsonPath("$.errors.taxCode").value(org.hamcrest.Matchers.containsString("Mã số thuế")));
            verifyNoInteractions(taxUseCase);
        }

        @Test
        void taxCodeSo_khongPhaiChuoi_thi400Req002() throws Exception {
            // Số JSON không còn bị tự đổi thành chuỗi (trước đây 3123456789 được nhận như "3123456789").
            mvc.perform(put(MINE).with(koc(user)).contentType(JSON).content("{\"taxCode\":3123456789}"))
                    .andExpectAll(badRequest("REQ_002"));
            mvc.perform(put(MINE).with(koc(user)).contentType(JSON).content("{\"taxCode\":123}"))
                    .andExpectAll(badRequest("REQ_002"));
            mvc.perform(put(MINE).with(koc(user)).contentType(JSON).content("{\"taxCode\":\"3123456789\"}"))
                    .andExpect(status().isOk());
            verify(taxUseCase).upsertMine(eq(kocId), any());
        }

        @ParameterizedTest(name = "[{index}] idNumber={0}")
        @ValueSource(strings = {"079212345678", "000000000000", "999999999999"})
        void idNumberHopLe12So(String idNumber) throws Exception {
            mvc.perform(put(MINE).with(koc(user)).contentType(JSON).content("{\"idNumber\":\"" + idNumber + "\"}"))
                    .andExpect(status().isOk());
            verify(taxUseCase).upsertMine(kocId, new ManageTaxProfileUseCase.UpsertCommand(null, idNumber, null));
        }

        @ParameterizedTest(name = "[{index}] idNumber={0}")
        @ValueSource(strings = {
                "12", "ABCDEFGHIJKL", "07921234567", // 11 số
                "0792123456789", // 13 số
                "079 212 345 678", "079-212-345-678", "07921234567a", "079212345678\\n1",
                "\uFF10\uFF17\uFF19\uFF12\uFF11\uFF12\uFF13\uFF14\uFF15\uFF16\uFF17\uFF18"})
        void idNumberSaiDinhDangThi400Req001(String idNumber) throws Exception {
            mvc.perform(put(MINE).with(koc(user)).contentType(JSON).content("{\"idNumber\":\"" + idNumber + "\"}"))
                    .andExpectAll(badRequest("REQ_001"))
                    .andExpect(jsonPath("$.errors.idNumber").value("Số CCCD phải gồm đúng 12 chữ số"));
            verifyNoInteractions(taxUseCase);
        }

        @Test
        void loiDinhDangKhongEchoLaiSoCccd() throws Exception {
            mvc.perform(put(MINE).with(koc(user)).contentType(JSON).content("{\"idNumber\":\"07921234567\"}"))
                    .andExpectAll(badRequest("REQ_001"))
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
                            .string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("07921234567"))));
        }

        @Test
        void trimHaiDauTruocKhiKiem_vaTruyenGiaTriDaTrim() throws Exception {
            mvc.perform(put(MINE).with(koc(user)).contentType(JSON)
                            .content("{\"taxCode\":\"  0312345678-001 \",\"idNumber\":\"\\t079212345678\\n\"}"))
                    .andExpect(status().isOk());
            verify(taxUseCase).upsertMine(kocId,
                    new ManageTaxProfileUseCase.UpsertCommand("0312345678-001", "079212345678", null));
        }

        @ParameterizedTest
        @ValueSource(strings = {"", " ", "   ", "\\t"})
        void blankLaGiuNguyen_khongBaoLoi(String blank) throws Exception {
            mvc.perform(put(MINE).with(koc(user)).contentType(JSON)
                            .content("{\"taxCode\":\"" + blank + "\",\"idNumber\":\"" + blank + "\"}"))
                    .andExpect(status().isOk());
            verify(taxUseCase).upsertMine(kocId, new ManageTaxProfileUseCase.UpsertCommand(null, null, null));
        }

        @Test
        void nullTuongMinhLaGiuNguyen() throws Exception {
            mvc.perform(put(MINE).with(koc(user)).contentType(JSON)
                            .content("{\"taxCode\":null,\"idNumber\":null,\"taxResident\":false}"))
                    .andExpect(status().isOk());
            verify(taxUseCase).upsertMine(kocId, new ManageTaxProfileUseCase.UpsertCommand(null, null, false));
        }

        @Test
        void caHaiFieldSaiThiTraLoiChoCaHai() throws Exception {
            mvc.perform(put(MINE).with(koc(user)).contentType(JSON).content("{\"taxCode\":\"x\",\"idNumber\":\"y\"}"))
                    .andExpectAll(badRequest("REQ_001"))
                    .andExpect(jsonPath("$.errors.taxCode").exists())
                    .andExpect(jsonPath("$.errors.idNumber").exists());
            verifyNoInteractions(taxUseCase);
        }

        @Test
        void mstDungNhungCccdSaiThiVan400() throws Exception {
            mvc.perform(put(MINE).with(koc(user)).contentType(JSON)
                            .content("{\"taxCode\":\"0312345678\",\"idNumber\":\"123\"}"))
                    .andExpectAll(badRequest("REQ_001"))
                    .andExpect(jsonPath("$.errors.taxCode").doesNotExist());
            verifyNoInteractions(taxUseCase);
        }

        @Test
        void quyen() throws Exception {
            mvc.perform(put(MINE).contentType(JSON).content("{}")).andExpect(status().isUnauthorized());
            mvc.perform(put(MINE).with(business()).contentType(JSON).content("{}")).andExpectAll(forbidden());
            mvc.perform(get(MINE).with(moderator())).andExpectAll(forbidden());
            mvc.perform(get("/api/v1/tax-profiles/koc/{id}", kocId).with(koc(user))).andExpectAll(forbidden());
            mvc.perform(get("/api/v1/tax-profiles/koc/{id}", kocId).with(business())).andExpectAll(forbidden());
        }

        @Test
        void getMineVaGetByKocId() throws Exception {
            when(taxUseCase.getByKocId(kocId)).thenReturn(Fixtures.tax(kocId, "079212345678"));
            mvc.perform(get(MINE).with(koc(user))).andExpect(status().isOk())
                    .andExpect(jsonPath("$.idNumber").value("0792****78"));
            mvc.perform(get("/api/v1/tax-profiles/koc/{id}", kocId).with(admin())).andExpect(status().isOk())
                    .andExpect(jsonPath("$.taxCode").value("0312345678"));
        }

        @Test
        void chuaKhaiThueThi404() throws Exception {
            when(taxUseCase.getByKocId(any())).thenThrow(new TaxProfileNotFoundException("Chưa có hồ sơ thuế"));
            mvc.perform(get(MINE).with(koc(user))).andExpectAll(notFound("KOC_001"));
            mvc.perform(get("/api/v1/tax-profiles/koc/{id}", UUID.randomUUID()).with(admin()))
                    .andExpectAll(notFound("KOC_001"));
        }

        @ParameterizedTest
        @ValueSource(strings = {"abc", "1234", "not-a-uuid"})
        void getByKocIdUuidSaiThi400(String bad) throws Exception {
            mvc.perform(get("/api/v1/tax-profiles/koc/{id}", bad).with(admin())).andExpectAll(badRequest("REQ_002"));
        }

        @Test
        void chuaCoHoSoKocThi404() throws Exception {
            UUID other = UUID.randomUUID();
            when(kocQuery.getMine(other)).thenThrow(new KocProfileNotFoundException("x"));
            mvc.perform(put(MINE).with(koc(other)).contentType(JSON).content("{}")).andExpectAll(notFound("KOC_001"));
        }
    }

    @Nested
    class Kyc {
        private static final String BASE = "/api/v1/koc-profiles/kyc";
        private final MockMultipartFile front = new MockMultipartFile("front_image", "f.jpg", "image/jpeg", new byte[]{1});
        private final MockMultipartFile back = new MockMultipartFile("back_image", "b.jpg", "image/jpeg", new byte[]{2});
        private final MockMultipartFile selfie = new MockMultipartFile("selfie_image", "s.jpg", "image/jpeg", new byte[]{3});

        @BeforeEach
        void stubKyc() {
            when(kycSession.verify(eq(user), any(), any(), any()))
                    .thenReturn(new KycStatusView("APPROVED", "APPROVED", "ok"));
        }

        @Test
        void happyStartSession() throws Exception {
            when(kycGateway.startSession(kocId)).thenReturn(
                    new KycGatewayPort.HostedSession("s1", "https://verify.test/s1", "sandbox", "NOT_STARTED"));
            mvc.perform(post(BASE + "/session").with(koc(user)))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.sessionId").value("s1"));
        }

        @Test
        void startSessionChiKocVaPhaiCoHoSo() throws Exception {
            mvc.perform(post(BASE + "/session")).andExpect(status().isUnauthorized());
            mvc.perform(post(BASE + "/session").with(admin())).andExpectAll(forbidden());
            UUID other = UUID.randomUUID();
            when(kocQuery.getMine(other)).thenThrow(new KocProfileNotFoundException("x"));
            mvc.perform(post(BASE + "/session").with(koc(other))).andExpectAll(notFound("KOC_001"));
            verify(kycGateway, never()).startSession(any());
        }

        @Test
        void happyVerifyDu3Anh() throws Exception {
            mvc.perform(multipart(BASE + "/verify").file(front).file(back).file(selfie).with(koc(user)))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.kycStatus").value("APPROVED"));
        }

        @Test
        void happyVerifyKhongCoMatSauVi_back_imageKhongBatBuoc() throws Exception {
            mvc.perform(multipart(BASE + "/verify").file(front).file(selfie).with(koc(user)))
                    .andExpect(status().isOk());
            verify(kycSession).verify(eq(user), any(), isNull(), any());
        }

        @Test
        void verifyThieuAnhBatBuocThi400() throws Exception {
            mvc.perform(multipart(BASE + "/verify").file(selfie).with(koc(user))).andExpect(status().isBadRequest());
            mvc.perform(multipart(BASE + "/verify").file(front).with(koc(user))).andExpectAll(badRequest("REQ_002"));
            verifyNoInteractions(kycSession);
        }

        @Test
        void verifyKhongPhaiMultipartThi4xx() throws Exception {
            mvc.perform(post(BASE + "/verify").with(koc(user)).contentType(JSON).content("{}"))
                    .andExpect(status().is4xxClientError());
        }

        @Test
        void verifyQuyen() throws Exception {
            mvc.perform(multipart(BASE + "/verify").file(front).file(selfie)).andExpect(status().isUnauthorized());
            mvc.perform(multipart(BASE + "/verify").file(front).file(selfie).with(business())).andExpectAll(forbidden());
            verifyNoInteractions(kycSession);
        }

        @ParameterizedTest(name = "[{index}] remote={0}/{1} → {2} {3}")
        @CsvSource(nullValues = "NULL", value = {
                "KYC_001,409,409,KYC_001", "NULL,409,409,KYC_001", "NULL,400,400,REQ_003", "NULL,404,404,KOC_001",
                "NULL,403,403,KOC_002", "NULL,502,502,SYS_002", "NULL,503,503,SYS_003", "NULL,504,504,SYS_004",
                "NULL,NULL,500,SYS_001", "REQ_003,500,400,REQ_003"})
        void loiTuKycServiceMapDungStatus(String remote, Integer http, int expected, String code) throws Exception {
            doThrow(new KycGatewayException("kyc lỗi", http, remote)).when(kycSession).verify(eq(user), any(), any(), any());
            mvc.perform(multipart(BASE + "/verify").file(front).file(selfie).with(koc(user)))
                    .andExpectAll(error(expected, code));
        }

        @Test
        void getStatus() throws Exception {
            when(kycQuery.getStatus(user)).thenReturn(new KycStatusView("NOT_STARTED", null, null));
            mvc.perform(get(BASE).with(koc(user))).andExpect(status().isOk())
                    .andExpect(jsonPath("$.kycStatus").value("NOT_STARTED"));
            mvc.perform(get(BASE)).andExpect(status().isUnauthorized());
            mvc.perform(get(BASE).with(business())).andExpectAll(forbidden());
        }

        @Test
        void identityLoiThi502() throws Exception {
            when(kycQuery.getStatus(user)).thenThrow(new IdentityLinkException("down", null));
            mvc.perform(get(BASE).with(koc(user))).andExpectAll(error(502, "SYS_002"));
        }
    }
}
