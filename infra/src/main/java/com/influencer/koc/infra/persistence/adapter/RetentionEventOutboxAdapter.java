package com.influencer.koc.infra.persistence.adapter;

import com.influencer.koc.core.application.port.out.RetentionEventOutboxPort;
import com.influencer.koc.infra.persistence.entity.RetentionOutboxJpaEntity;
import com.influencer.koc.infra.persistence.repository.RetentionOutboxJpaRepository;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.UUID;

@Component
public class RetentionEventOutboxAdapter implements RetentionEventOutboxPort {
    private final RetentionOutboxJpaRepository repository;

    public RetentionEventOutboxAdapter(RetentionOutboxJpaRepository repository) {
        this.repository = repository;
    }

    @Override
    public void profileDeleted(UUID kocId, Instant occurredAt) {
        repository.save(RetentionOutboxJpaEntity.profileDeleted(kocId, occurredAt));
    }
}
