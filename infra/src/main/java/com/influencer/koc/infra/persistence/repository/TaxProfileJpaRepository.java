package com.influencer.koc.infra.persistence.repository;

import com.influencer.koc.infra.persistence.entity.TaxProfileEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface TaxProfileJpaRepository extends JpaRepository<TaxProfileEntity, UUID> {

    TaxProfileEntity findByKocId(UUID kocId);

    void deleteByKocId(UUID kocId);
}
