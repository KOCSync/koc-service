package com.influencer.koc.core.application.service;

import com.influencer.koc.core.application.port.in.ManagePayoutAccountUseCase.UpsertCommand;
import com.influencer.koc.core.application.port.out.KocAuditLogPort;
import com.influencer.koc.core.application.port.out.PayoutAccountRepositoryPort;
import com.influencer.koc.core.domain.exception.BadRequestException;
import com.influencer.koc.core.domain.model.KocAuditEventType;
import com.influencer.koc.core.domain.model.KocAuditLog;
import com.influencer.koc.core.domain.model.PayoutAccount;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PayoutAccountServiceTest {

    private final Map<UUID, PayoutAccount> store = new HashMap<>();
    private final List<KocAuditLog> audit = new ArrayList<>();
    private final PayoutAccountService service = new PayoutAccountService(new PayoutAccountRepositoryPort() {
        @Override
        public Optional<PayoutAccount> findByKocId(UUID kocId) {
            return Optional.ofNullable(store.get(kocId));
        }

        @Override
        public PayoutAccount save(PayoutAccount account) {
            store.put(account.getKocId(), account);
            return account;
        }
    }, new KocAuditLogPort() {
        @Override
        public void append(KocAuditLog entry) {
            audit.add(entry);
        }
    });

    @Test
    void upsertNormalizesAndKeepsSameRow() {
        UUID koc = UUID.randomUUID();
        PayoutAccount first = service.upsertMine(koc, new UpsertCommand(" 970415 ", "0123 456 789", "Trần  Hà Linh"));
        assertThat(first.getBankBin()).isEqualTo("970415");
        assertThat(first.getAccountNumber()).isEqualTo("0123456789");
        assertThat(first.getAccountHolderName()).isEqualTo("TRAN HA LINH");
        assertThat(first.maskedAccountNumber()).endsWith("6789").doesNotContain("0123");

        PayoutAccount second = service.upsertMine(koc, new UpsertCommand("970436", "9988776655", "Đặng Văn A"));
        assertThat(second.getId()).isEqualTo(first.getId());
        assertThat(second.getAccountHolderName()).isEqualTo("DANG VAN A");
        assertThat(service.findByKocId(koc)).contains(second);
        assertThat(audit).extracting(KocAuditLog::getEventType)
                .containsExactly(KocAuditEventType.PAYOUT_ACCOUNT_SAVED, KocAuditEventType.PAYOUT_ACCOUNT_SAVED);
        assertThat(audit.get(0).getPayloadSummary()).doesNotContain("0123456789");
    }

    @Test
    void rejectsInvalidInput() {
        UUID koc = UUID.randomUUID();
        assertThatThrownBy(() -> service.upsertMine(koc, new UpsertCommand("9704", "0123456789", "A B")))
                .isInstanceOf(BadRequestException.class).hasMessageContaining("BIN");
        assertThatThrownBy(() -> service.upsertMine(koc, new UpsertCommand("970415", "12-34", "A B")))
                .isInstanceOf(BadRequestException.class).hasMessageContaining("Số tài khoản");
        assertThatThrownBy(() -> service.upsertMine(koc, new UpsertCommand("970415", "0123456789", "A1")))
                .isInstanceOf(BadRequestException.class).hasMessageContaining("Tên chủ tài khoản");
        assertThat(store).isEmpty();
        assertThat(audit).isEmpty();
    }
}
