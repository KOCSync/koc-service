package com.influencer.koc.core.application.service;

import com.influencer.koc.core.application.port.in.ManageTaxProfileUseCase.UpsertCommand;
import com.influencer.koc.core.application.port.out.KocAuditLogPort;
import com.influencer.koc.core.application.port.out.KycGatewayPort;
import com.influencer.koc.core.application.port.out.TaxProfileRepositoryPort;
import com.influencer.koc.core.domain.exception.BadRequestException;
import com.influencer.koc.core.domain.model.KocAuditEventType;
import com.influencer.koc.core.domain.model.KocAuditLog;
import com.influencer.koc.core.domain.model.TaxProfile;
import com.influencer.koc.core.domain.util.DocumentHash;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Bước 4: upsert tax bị chặn khi số CCCD khai báo lệch CCCD đã verify (hash từ kyc-service). */
class TaxProfileManagementServiceTest {

    private static final String HMAC_KEY = "test-hmac-key";
    private static final UUID KOC_ID = UUID.randomUUID();
    private static final String VERIFIED_ID_NUMBER = "012345678901";

    private final FakeTaxRepo taxRepo = new FakeTaxRepo();
    private final FakeKycGateway kycGateway = new FakeKycGateway();
    private final FakeAuditLog auditLog = new FakeAuditLog();

    private TaxProfileManagementService service() {
        return new TaxProfileManagementService(taxRepo, kycGateway, auditLog, HMAC_KEY);
    }

    /** Kyc-service đã verify → record có documentHash. */
    private void givenVerifiedRecord() {
        kycGateway.record = new KycGatewayPort.KycRecord(
                "APPROVED", "ID_PASS", DocumentHash.of(VERIFIED_ID_NUMBER, HMAC_KEY));
    }

    @Test
    void chuaKyC_khaiIdNumberBatKy_pass() { // record rỗng → không so
        TaxProfile result = service().upsertMine(KOC_ID, new UpsertCommand(null, "999999999999", null));

        assertThat(result.getIdNumber()).isEqualTo("999999999999");
    }

    @Test
    void daKyC_idNumberKhop_pass() {
        givenVerifiedRecord();

        TaxProfile result = service().upsertMine(KOC_ID, new UpsertCommand(null, VERIFIED_ID_NUMBER, null));

        assertThat(result.getIdNumber()).isEqualTo(VERIFIED_ID_NUMBER);
    }

    @Test
    void daKyC_idNumberCoKhoangTrangHaiDau_trimRoiSo_pass() {
        givenVerifiedRecord();

        TaxProfile result = service().upsertMine(KOC_ID, new UpsertCommand(null, "  012345678901\t", null));

        assertThat(result.getIdNumber()).isEqualTo(VERIFIED_ID_NUMBER); // lưu bản đã trim
    }

    @Test
    void idNumberCoKhoangTrangHoacGachOGiua_400_khongGoiKyc() {
        givenVerifiedRecord();
        kycGateway.calls = 0;

        for (String bad : List.of("012 345-678 901", "012-345-678-901", "01234567890", "0123456789012", "01234567890A")) {
            assertThatThrownBy(() -> service().upsertMine(KOC_ID, new UpsertCommand(null, bad, null)))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessage("Số CCCD phải gồm đúng 12 chữ số");
        }
        assertThat(kycGateway.calls).isZero(); // sai định dạng chặn trước khi so KYC
        assertThat(taxRepo.saved).isNull();
        assertThat(auditLog.logs).isEmpty();
    }

    @Test
    void taxCodeHopLe_trimVaLuu() {
        for (String ok : List.of("0312345678", " 0312345678-001 ", "012345678901")) {
            TaxProfile result = service().upsertMine(KOC_ID, new UpsertCommand(ok, null, null));
            assertThat(result.getTaxCode()).isEqualTo(ok.strip());
        }
    }

    @Test
    void taxCodeSaiDinhDang_400_khongGhiDe() {
        for (String bad : List.of("88888888", "0312345678001", "0312345678-01", "031234567a", "03123 45678")) {
            assertThatThrownBy(() -> service().upsertMine(KOC_ID, new UpsertCommand(bad, null, null)))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessageStartingWith("Mã số thuế phải gồm")
                    .hasMessageNotContaining(bad);
        }
        assertThat(taxRepo.saved).isNull();
    }

    @Test
    void taxCodeSai_duCccdDung_van400() {
        assertThatThrownBy(() -> service().upsertMine(KOC_ID, new UpsertCommand("abc", VERIFIED_ID_NUMBER, true)))
                .isInstanceOf(BadRequestException.class);
        assertThat(taxRepo.saved).isNull();
    }

    @Test
    void blankLaGiuNguyenGiaTriCu() {
        service().upsertMine(KOC_ID, new UpsertCommand("0312345678", "012345678901", true));

        TaxProfile result = service().upsertMine(KOC_ID, new UpsertCommand("   ", "", false));

        assertThat(result.getTaxCode()).isEqualTo("0312345678");
        assertThat(result.getIdNumber()).isEqualTo("012345678901");
        assertThat(result.getTaxResident()).isFalse();
        assertThat(auditLog.logs.get(1).getPayloadSummary()).contains("hasTaxCode\":\"false");
    }

    @Test
    void daKyC_idNumberLech_400() {
        givenVerifiedRecord();

        assertThatThrownBy(() -> service().upsertMine(KOC_ID, new UpsertCommand(null, "999999999999", null)))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("không khớp CCCD đã xác thực");
        assertThat(taxRepo.saved).isNull(); // không được ghi đè hồ sơ thuế cũ
    }

    @Test
    void daKyC_idNumberNull_khongSo_pass() {
        givenVerifiedRecord();

        TaxProfile result = service().upsertMine(KOC_ID, new UpsertCommand("0312345678", null, true));

        assertThat(result.getTaxCode()).isEqualTo("0312345678");
        assertThat(result.getTaxResident()).isTrue();
    }

    @Test
    void recordKhongCoHash_khaiBatKy_pass() { // verify nhưng hash null → bỏ qua so sánh
        kycGateway.record = new KycGatewayPort.KycRecord("APPROVED", "ID_PASS", null);

        TaxProfile result = service().upsertMine(KOC_ID, new UpsertCommand(null, "999999999999", null));

        assertThat(result.getIdNumber()).isEqualTo("999999999999");
    }

    @Test
    void thieuHmacKey_throwsIllegalState() {
        assertThatThrownBy(() -> new TaxProfileManagementService(taxRepo, kycGateway, auditLog, " "))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("document-hmac-key");
    }

    @Test
    void upsert_khongPII_vaGhiAudit() {
        givenVerifiedRecord();

        service().upsertMine(KOC_ID, new UpsertCommand(null, VERIFIED_ID_NUMBER, null));

        assertThat(auditLog.logs).hasSize(1);
        KocAuditLog log = auditLog.logs.get(0);
        assertThat(log.getEventType()).isEqualTo(KocAuditEventType.TAX_PROFILE_SAVED);
        assertThat(log.getEntityType()).isEqualTo(KocAuditLog.ENTITY_TAX_PROFILE);
        assertThat(log.getStatusFrom()).isNull(); // lần đầu tạo
        assertThat(log.getStatusTo()).isEqualTo("SAVED");
        assertThat(log.getPayloadSummary()).contains("hasIdNumber\":\"true");
        // KHÔNG PII: số CCCD/tax code không được nằm trong summary
        assertThat(log.getPayloadSummary()).doesNotContain(VERIFIED_ID_NUMBER);
    }

    @Test
    void beCCCDlech_ghiAuditError() {
        givenVerifiedRecord();

        assertThatThrownBy(() -> service().upsertMine(KOC_ID, new UpsertCommand(null, "999999999999", null)))
                .isInstanceOf(BadRequestException.class);

        assertThat(auditLog.logs).hasSize(1);
        assertThat(auditLog.logs.get(0).getEventType()).isEqualTo(KocAuditEventType.ERROR);
        assertThat(auditLog.logs.get(0).getPayloadSummary()).contains("DOCUMENT_MISMATCH");
    }

    private static final class FakeAuditLog implements KocAuditLogPort {
        final List<KocAuditLog> logs = new ArrayList<>();

        @Override public void append(KocAuditLog log) {
            logs.add(log);
        }
    }

    private static final class FakeTaxRepo implements TaxProfileRepositoryPort {
        TaxProfile saved;

        @Override public Optional<TaxProfile> findByKocId(UUID kocId) {
            return Optional.ofNullable(saved);
        }
        @Override public TaxProfile save(TaxProfile t) { saved = t; return t; }
        @Override public void deleteById(UUID id) { saved = null; }
    }

    private static final class FakeKycGateway implements KycGatewayPort {
        KycRecord record;
        int calls;

        @Override public Optional<KycRecord> getRecord(UUID kocId) {
            calls++;
            return Optional.ofNullable(record);
        }
        @Override public KycRecord verify(UUID kocId, UUID userId, byte[] frontImage,
                                          byte[] backImage, byte[] selfieImage) {
            throw new UnsupportedOperationException();
        }
    }
}
