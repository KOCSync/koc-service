package com.influencer.koc.infra.persistence.repository;

import com.influencer.koc.core.domain.model.SampleDeliveryStatus;
import com.influencer.koc.infra.persistence.entity.SampleDeliveryEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public interface SampleDeliveryJpaRepository extends JpaRepository<SampleDeliveryEntity, UUID> {

    List<SampleDeliveryEntity> findByKocIdOrderBySentAtDesc(UUID kocId);

    List<SampleDeliveryEntity> findByBusinessIdOrderBySentAtDesc(UUID businessId);

    List<SampleDeliveryEntity> findByStatusOrderBySentAtDesc(SampleDeliveryStatus status);

    @Query("select d from SampleDeliveryEntity d "
            + "where d.status = :status and d.publishDeadline is not null "
            + "and d.publishDeadline < :now")
    List<SampleDeliveryEntity> findOverdue(@Param("status") SampleDeliveryStatus status,
                                           @Param("now") LocalDateTime now);
}
