package com.influencer.koc.api.web.request;

import com.influencer.koc.core.domain.exception.KocProfileNotFoundException;
import com.influencer.koc.core.domain.model.PayoutAccount;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.AdditionalAnswers.returnsFirstArg;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * /api/v1/payout-accounts/mine — tài khoản nhận thù lao. Dùng PayoutAccountService THẬT để kiểm luật
 * BIN 6 số, số TK 4-30 chữ/số, tên chủ TK 2-100 chữ cái (bỏ dấu, in hoa) qua HTTP.
 */
class PayoutAccountRequestTest extends ApiWebMvcTestBase {

    private static final String URL = "/api/v1/payout-accounts/mine";
    private final UUID user = UUID.randomUUID();
    private final UUID kocId = UUID.randomUUID();

    @BeforeEach
    void stubs() {
        when(kocQuery.getMine(user)).thenReturn(Fixtures.profile(kocId, user));
        when(payoutRepo.save(any())).thenAnswer(returnsFirstArg());
    }

    private static String body(String bin, String number, String holder) {
        return "{\"bankBin\":" + q(bin) + ",\"accountNumber\":" + q(number) + ",\"accountHolderName\":" + q(holder) + "}";
    }

    private static String q(String v) {
        return v == null ? "null" : "\"" + v + "\"";
    }

    @Test
    void happyLuuVaChuanHoaSoTkVaTenChuTk() throws Exception {
        mvc.perform(put(URL).with(koc(user)).contentType(JSON).content(body("970436", "0123 456 789", "Nguyễn Văn Đức")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.configured").value(true))
                .andExpect(jsonPath("$.bankBin").value("970436"))
                .andExpect(jsonPath("$.accountNumber").value("0123456789"))
                .andExpect(jsonPath("$.accountHolderName").value("NGUYEN VAN DUC"));
        var saved = ArgumentCaptor.forClass(PayoutAccount.class);
        verify(payoutRepo).save(saved.capture());
        assertThat(saved.getValue().getKocId()).isEqualTo(kocId);
        verify(auditLog).append(any());
    }

    @Test
    void happyCapNhatTaiKhoanDaCo() throws Exception {
        when(payoutRepo.findByKocId(kocId)).thenReturn(Optional.of(Fixtures.payout(kocId)));
        mvc.perform(put(URL).with(koc(user)).contentType(JSON).content(body("970422", "ABC123xyz", "tran thi b")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bankBin").value("970422"))
                .andExpect(jsonPath("$.accountHolderName").value("TRAN THI B"));
    }

    @ParameterizedTest(name = "[{index}] bin={0} so={1} ten={2}")
    @CsvSource(delimiter = '|', value = {
            "970436|1234|AB",                                 // biên dưới: số TK 4, tên 2
            "970436|123456789012345678901234567890|AB",       // biên trên số TK: 30
            "000000|0000|NGUYEN VAN A"})
    void bienHopLeThi200(String bin, String number, String holder) throws Exception {
        mvc.perform(put(URL).with(koc(user)).contentType(JSON).content(body(bin, number, holder)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.configured").value(true));
    }

    @Test
    void tenChuTkDung100KyTuThiHopLe() throws Exception {
        mvc.perform(put(URL).with(koc(user)).contentType(JSON).content(body("970436", "1234", "A".repeat(100))))
                .andExpect(status().isOk());
    }

    @Test
    void bodyRongThieuCa3FieldThi400Req001() throws Exception {
        mvc.perform(put(URL).with(koc(user)).contentType(JSON).content("{}"))
                .andExpectAll(badRequest("REQ_001"))
                .andExpect(jsonPath("$.errors.bankBin").isNotEmpty())
                .andExpect(jsonPath("$.errors.accountNumber").isNotEmpty())
                .andExpect(jsonPath("$.errors.accountHolderName").isNotEmpty());
        verify(payoutRepo, never()).save(any());
    }

    @ParameterizedTest(name = "[{index}] {0}")
    @CsvSource(delimiter = '|', nullValues = "NULL", value = {
            "bankBin|NULL|0123456789|NGUYEN VAN A",
            "bankBin|''|0123456789|NGUYEN VAN A",
            "bankBin|'   '|0123456789|NGUYEN VAN A",
            "accountNumber|970436|NULL|NGUYEN VAN A",
            "accountNumber|970436|''|NGUYEN VAN A",
            "accountNumber|970436|'  '|NGUYEN VAN A",
            "accountHolderName|970436|0123456789|NULL",
            "accountHolderName|970436|0123456789|''",
            "accountHolderName|970436|0123456789|'   '"})
    void thieuHoacRongTungFieldThi400Req001(String field, String bin, String number, String holder) throws Exception {
        mvc.perform(put(URL).with(koc(user)).contentType(JSON).content(body(bin, number, holder)))
                .andExpectAll(badRequest("REQ_001"))
                .andExpect(jsonPath("$.errors." + field).isNotEmpty());
        verify(payoutRepo, never()).save(any());
    }

    static java.util.stream.Stream<org.junit.jupiter.params.provider.Arguments> overLength() {
        return java.util.stream.Stream.of(
                org.junit.jupiter.params.provider.Arguments.of("bankBin", "9704361"),          // 7 > max 6
                org.junit.jupiter.params.provider.Arguments.of("bankBin", " 970436"),          // 7 kể cả khoảng trắng
                org.junit.jupiter.params.provider.Arguments.of("accountNumber", "1".repeat(41)), // 41 > 40
                org.junit.jupiter.params.provider.Arguments.of("accountHolderName", "A".repeat(101))); // 101 > 100
    }

    @ParameterizedTest(name = "[{index}] {0}")
    @org.junit.jupiter.params.provider.MethodSource("overLength")
    void vuotDoDaiDtoThi400Req001(String field, String value) throws Exception {
        String bin = field.equals("bankBin") ? value : "970436";
        String number = field.equals("accountNumber") ? value : "0123456789";
        String holder = field.equals("accountHolderName") ? value : "NGUYEN VAN A";
        mvc.perform(put(URL).with(koc(user)).contentType(JSON).content(body(bin, number, holder)))
                .andExpectAll(badRequest("REQ_001"))
                .andExpect(jsonPath("$.errors." + field).isNotEmpty());
    }

    @ParameterizedTest(name = "[{index}] BIN sai: {0}")
    @ValueSource(strings = {"97043", "1", "97043a", "ABCDEF", "97-436", "97 436", "９７０４３６"})
    void binSaiDinhDangThi400Req003(String bin) throws Exception {
        mvc.perform(put(URL).with(koc(user)).contentType(JSON).content(body(bin, "0123456789", "NGUYEN VAN A")))
                .andExpectAll(badRequest("REQ_003"))
                .andExpect(jsonPath("$.message").value("Mã ngân hàng (BIN) phải gồm 6 chữ số"));
        verify(payoutRepo, never()).save(any());
    }

    @ParameterizedTest(name = "[{index}] số TK sai: {0}")
    @ValueSource(strings = {"123", "1", "0123-456-789", "0123.456789", "0123456789@", "SốTK1234", "0123_4567",
            "1234567890123456789012345678901"}) // 31 ký tự: qua DTO (≤40) nhưng domain chặn (≤30)
    void soTaiKhoanSaiDinhDangThi400Req003(String number) throws Exception {
        mvc.perform(put(URL).with(koc(user)).contentType(JSON).content(body("970436", number, "NGUYEN VAN A")))
                .andExpectAll(badRequest("REQ_003"))
                .andExpect(jsonPath("$.message").value("Số tài khoản 4-30 ký tự, chỉ gồm chữ và số"));
        verify(payoutRepo, never()).save(any());
    }

    @ParameterizedTest(name = "[{index}] tên sai: {0}")
    @ValueSource(strings = {"A", "Nguyen Van 3", "NGUYEN@VAN", "NGUYEN-VAN", "O'NEIL", "李小龍"})
    void tenChuTaiKhoanSaiThi400Req003(String holder) throws Exception {
        mvc.perform(put(URL).with(koc(user)).contentType(JSON).content(body("970436", "0123456789", holder)))
                .andExpectAll(badRequest("REQ_003"))
                .andExpect(jsonPath("$.message").value("Tên chủ tài khoản 2-100 ký tự, chỉ gồm chữ cái"));
        verify(payoutRepo, never()).save(any());
    }

    @Test
    void soThayChoChuoiThi400Req002_khongTuEpThanhChuoi() throws Exception {
        // BIN/số tài khoản phải gửi dạng chuỗi (giữ số 0 đầu); số JSON không còn bị tự đổi thành chuỗi.
        mvc.perform(put(URL).with(koc(user)).contentType(JSON)
                        .content("{\"bankBin\":970436,\"accountNumber\":\"123456789\",\"accountHolderName\":\"NGUYEN VAN A\"}"))
                .andExpectAll(badRequest("REQ_002"));
        mvc.perform(put(URL).with(koc(user)).contentType(JSON)
                        .content("{\"bankBin\":\"970436\",\"accountNumber\":123456789,\"accountHolderName\":\"NGUYEN VAN A\"}"))
                .andExpectAll(badRequest("REQ_002"));
        mvc.perform(put(URL).with(koc(user)).contentType(JSON)
                        .content("{\"bankBin\":\"970436\",\"accountNumber\":\"123456789\",\"accountHolderName\":true}"))
                .andExpectAll(badRequest("REQ_002"));
        verify(payoutRepo, never()).save(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"{", "[]", "{\"bankBin\":{},\"accountNumber\":\"1234\",\"accountHolderName\":\"AB\"}",
            "{\"bankBin\":\"970436\",\"accountNumber\":[1,2],\"accountHolderName\":\"AB\"}"})
    void jsonHongHoacSaiKieuThi400Req002(String raw) throws Exception {
        mvc.perform(put(URL).with(koc(user)).contentType(JSON).content(raw)).andExpectAll(badRequest("REQ_002"));
    }

    @Test
    void khongBodyThi400Req002() throws Exception {
        mvc.perform(put(URL).with(koc(user)).contentType(JSON)).andExpectAll(badRequest("REQ_002"));
    }

    @Test
    void quyenChiKoc() throws Exception {
        String ok = body("970436", "0123456789", "NGUYEN VAN A");
        mvc.perform(put(URL).contentType(JSON).content(ok)).andExpect(status().isUnauthorized());
        mvc.perform(get(URL)).andExpect(status().isUnauthorized());
        for (var who : new org.springframework.test.web.servlet.request.RequestPostProcessor[]{admin(), business(), moderator()}) {
            mvc.perform(put(URL).with(who).contentType(JSON).content(ok)).andExpectAll(forbidden());
            mvc.perform(get(URL).with(who)).andExpectAll(forbidden());
        }
        verify(payoutRepo, never()).save(any());
    }

    @Test
    void chuaCoHoSoKocThi404() throws Exception {
        UUID other = UUID.randomUUID();
        when(kocQuery.getMine(other)).thenThrow(new KocProfileNotFoundException("Chưa có hồ sơ KOC"));
        mvc.perform(put(URL).with(koc(other)).contentType(JSON).content(body("970436", "0123456789", "AB")))
                .andExpectAll(notFound("KOC_001"));
        mvc.perform(get(URL).with(koc(other))).andExpectAll(notFound("KOC_001"));
    }

    @Test
    void getMineChuaKhaiThiConfiguredFalse() throws Exception {
        mvc.perform(get(URL).with(koc(user)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.configured").value(false))
                .andExpect(jsonPath("$.accountNumber").doesNotExist());
    }

    @Test
    void getMineDaKhaiThiTraDayDu() throws Exception {
        when(payoutRepo.findByKocId(kocId)).thenReturn(Optional.of(Fixtures.payout(kocId)));
        mvc.perform(get(URL).with(koc(user)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.configured").value(true))
                .andExpect(jsonPath("$.accountNumber").value("0123456789"));
    }
}
