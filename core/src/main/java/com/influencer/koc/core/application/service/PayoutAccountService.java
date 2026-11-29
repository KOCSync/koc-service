package com.influencer.koc.core.application.service;

import com.influencer.koc.core.application.port.in.ManagePayoutAccountUseCase;
import com.influencer.koc.core.application.port.out.KocAuditLogPort;
import com.influencer.koc.core.application.port.out.PayoutAccountRepositoryPort;
import com.influencer.koc.core.domain.model.KocAuditEventType;
import com.influencer.koc.core.domain.model.KocAuditLog;
import com.influencer.koc.core.domain.model.PayoutAccount;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/** Upsert tài khoản nhận tiền theo kocId; mỗi lần lưu ghi koc_audit_log (không ghi số tài khoản). */
public class PayoutAccountService implements ManagePayoutAccountUseCase {

    private final PayoutAccountRepositoryPort repository;
    private final KocAuditLogPort auditLog;

    public PayoutAccountService(PayoutAccountRepositoryPort repository, KocAuditLogPort auditLog) {
        this.repository = Objects.requireNonNull(repository, "repository");
        this.auditLog = Objects.requireNonNull(auditLog, "auditLog");
    }

    @Override
    public PayoutAccount upsertMine(UUID kocId, UpsertCommand command) {
        Optional<PayoutAccount> existing = repository.findByKocId(kocId);
        PayoutAccount account;
        if (existing.isPresent()) {
            account = existing.get();
            account.change(command.bankBin(), command.accountNumber(), command.accountHolderName());
        } else {
            account = PayoutAccount.create(kocId, command.bankBin(), command.accountNumber(),
                    command.accountHolderName());
        }
        PayoutAccount saved = repository.save(account);
        auditLog.append(KocAuditLog.append(kocId, KocAuditLog.ENTITY_PAYOUT_ACCOUNT, saved.getId(),
                KocAuditEventType.PAYOUT_ACCOUNT_SAVED, existing.isPresent() ? "EXISTED" : null, "SAVED", kocId,
                KocAuditLog.json("bankBin", saved.getBankBin()), Instant.now()));
        return saved;
    }

    @Override
    public Optional<PayoutAccount> findByKocId(UUID kocId) {
        return repository.findByKocId(kocId);
    }
}
