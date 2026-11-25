package com.influencer.koc.infra.persistence.repository;

import com.influencer.koc.infra.persistence.entity.KocProfileEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.UUID;
import java.util.Optional;

public interface KocProfileJpaRepository extends JpaRepository<KocProfileEntity, UUID>,
        JpaSpecificationExecutor<KocProfileEntity> {

    boolean existsByUserId(UUID userId);

    Optional<KocProfileEntity> findByCode(String code);
    boolean existsByCode(String code);

    KocProfileEntity findByUserId(UUID userId);
}
