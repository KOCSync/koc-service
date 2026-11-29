package com.influencer.koc.infra.persistence.repository;

import com.influencer.koc.infra.persistence.entity.KocProfileEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.UUID;
import java.util.Optional;

public interface KocProfileJpaRepository extends JpaRepository<KocProfileEntity, UUID>,
        JpaSpecificationExecutor<KocProfileEntity> {

    boolean existsByUserId(UUID userId);

    @Query("select p.code from KocProfileEntity p where p.id = :id")
    Optional<String> findCodeById(@Param("id") UUID id);

    Optional<KocProfileEntity> findByCode(String code);
    boolean existsByCode(String code);

    KocProfileEntity findByUserId(UUID userId);
}
