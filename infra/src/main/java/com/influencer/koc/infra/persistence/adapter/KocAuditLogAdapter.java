package com.influencer.koc.infra.persistence.adapter;

import com.influencer.koc.core.application.port.out.KocAuditLogPort;
import com.influencer.koc.core.domain.model.KocAuditLog;
import com.influencer.koc.infra.persistence.entity.KocAuditLogJpaEntity;
import com.influencer.koc.infra.persistence.repository.KocAuditLogJpaRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Adapter append-only cho koc_audit_log — chỉ insert, không update/delete. */
@Component
public class KocAuditLogAdapter implements KocAuditLogPort {

    private final KocAuditLogJpaRepository jpaRepository;

    public KocAuditLogAdapter(KocAuditLogJpaRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    @Transactional
    public void append(KocAuditLog log) {
        jpaRepository.save(KocAuditLogJpaEntity.from(log));
    }
}
