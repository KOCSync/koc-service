package com.influencer.koc.infra.persistence.adapter;

import com.influencer.koc.core.application.port.out.PayoutAccountRepositoryPort;
import com.influencer.koc.core.application.port.out.PiiCipherPort;
import com.influencer.koc.core.domain.model.PayoutAccount;
import com.influencer.koc.infra.persistence.entity.PayoutAccountEntity;
import com.influencer.koc.infra.persistence.repository.PayoutAccountJpaRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

/** Mã hoá / giải mã số tài khoản (PII key như số CCCD): DB chỉ chứa ciphertext. */
@Component
@Transactional(readOnly = true)
public class PayoutAccountRepositoryAdapter implements PayoutAccountRepositoryPort {

    private final PayoutAccountJpaRepository jpa;
    private final PiiCipherPort piiCipher;

    public PayoutAccountRepositoryAdapter(PayoutAccountJpaRepository jpa, PiiCipherPort piiCipher) {
        this.jpa = jpa;
        this.piiCipher = piiCipher;
    }

    @Override
    public Optional<PayoutAccount> findByKocId(UUID kocId) {
        return jpa.findFirstByKocIdOrderByUpdatedAtDesc(kocId)
                .map(e -> e.toDomain(piiCipher.decrypt(e.getAccountNumberEncrypted())));
    }

    @Override
    @Transactional
    public PayoutAccount save(PayoutAccount account) {
        String encrypted = piiCipher.encrypt(account.getAccountNumber());
        PayoutAccountEntity entity = jpa.findById(account.getId())
                .map(existing -> {
                    existing.apply(account, encrypted);
                    return existing;
                })
                .orElseGet(() -> PayoutAccountEntity.from(account, encrypted));
        return jpa.save(entity).toDomain(account.getAccountNumber());
    }
}
