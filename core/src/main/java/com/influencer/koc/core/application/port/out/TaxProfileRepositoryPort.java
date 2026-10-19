package com.influencer.koc.core.application.port.out;

import com.influencer.koc.core.domain.model.TaxProfile;

import java.util.Optional;
import java.util.UUID;

/** Outbound: lưu trữ hồ sơ thuế (adapter JPA ở infra). */
public interface TaxProfileRepositoryPort {

    Optional<TaxProfile> findByKocId(UUID kocId);

    TaxProfile save(TaxProfile taxProfile);

    void deleteById(UUID id);
}
