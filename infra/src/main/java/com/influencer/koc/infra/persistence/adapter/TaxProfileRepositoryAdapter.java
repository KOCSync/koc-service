package com.influencer.koc.infra.persistence.adapter;

import com.influencer.koc.core.application.port.out.TaxProfileRepositoryPort;
import com.influencer.koc.core.domain.model.TaxProfile;
import com.influencer.koc.infra.persistence.entity.TaxProfileEntity;
import com.influencer.koc.infra.persistence.repository.TaxProfileJpaRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

/** Adapter JPA cho hồ sơ thuế. */
@Component
@Transactional(readOnly = true)
public class TaxProfileRepositoryAdapter implements TaxProfileRepositoryPort {

    private final TaxProfileJpaRepository jpaRepository;

    public TaxProfileRepositoryAdapter(TaxProfileJpaRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    public Optional<TaxProfile> findByKocId(UUID kocId) {
        return Optional.ofNullable(jpaRepository.findByKocId(kocId)).map(TaxProfileEntity::toDomain);
    }

    @Override
    @Transactional
    public TaxProfile save(TaxProfile taxProfile) {
        TaxProfileEntity entity = jpaRepository.findById(taxProfile.getId())
                .map(existing -> {
                    existing.apply(taxProfile);
                    return existing;
                })
                .orElseGet(() -> TaxProfileEntity.from(taxProfile));
        return jpaRepository.save(entity).toDomain();
    }

    @Override
    @Transactional
    public void deleteById(UUID id) {
        jpaRepository.deleteById(id);
    }
}
