package com.influencer.koc.infra.persistence.adapter;

import com.influencer.koc.core.application.port.out.PiiCipherPort;
import com.influencer.koc.core.application.port.out.TaxProfileRepositoryPort;
import com.influencer.koc.core.domain.model.TaxProfile;
import com.influencer.koc.infra.persistence.entity.TaxProfileEntity;
import com.influencer.koc.infra.persistence.repository.TaxProfileJpaRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

/**
 * Adapter JPA cho hồ sơ thuế — mã hóa/giải mã số CCCD (A7):
 * domain làm việc với plaintext, DB chỉ chứa ciphertext.
 */
@Component
@Transactional(readOnly = true)
public class TaxProfileRepositoryAdapter implements TaxProfileRepositoryPort {

    private final TaxProfileJpaRepository jpaRepository;
    private final PiiCipherPort piiCipher;

    public TaxProfileRepositoryAdapter(TaxProfileJpaRepository jpaRepository,
                                       PiiCipherPort piiCipher) {
        this.jpaRepository = jpaRepository;
        this.piiCipher = piiCipher;
    }

    @Override
    public Optional<TaxProfile> findByKocId(UUID kocId) {
        return Optional.ofNullable(jpaRepository.findByKocId(kocId))
                .map(entity -> entity.toDomain(piiCipher.decrypt(entity.getIdNumberEncrypted())));
    }

    @Override
    @Transactional
    public TaxProfile save(TaxProfile taxProfile) {
        String encrypted = piiCipher.encrypt(taxProfile.getIdNumber());
        TaxProfileEntity entity = jpaRepository.findById(taxProfile.getId())
                .map(existing -> {
                    existing.apply(taxProfile, encrypted);
                    return existing;
                })
                .orElseGet(() -> TaxProfileEntity.from(taxProfile, encrypted));
        return jpaRepository.save(entity).toDomain(taxProfile.getIdNumber());
    }

    @Override
    @Transactional
    public void deleteById(UUID id) {
        jpaRepository.deleteById(id);
    }
}
