package com.influencer.koc.infra.persistence.repository;

import com.influencer.koc.infra.persistence.entity.RetentionOutboxJpaEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.UUID;

public interface RetentionOutboxJpaRepository extends JpaRepository<RetentionOutboxJpaEntity, UUID> {
    List<RetentionOutboxJpaEntity> findTop100ByPublishedAtIsNullOrderByOccurredAtAsc();

    @Query(value = "SELECT * FROM retention_outbox WHERE published_at IS NULL " +
            "ORDER BY occurred_at ASC LIMIT 100 FOR UPDATE SKIP LOCKED", nativeQuery = true)
    List<RetentionOutboxJpaEntity> claimPendingBatch();
}
