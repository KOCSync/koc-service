package com.influencer.koc.infra.persistence.repository;

import com.influencer.koc.infra.persistence.entity.KocAuditLogJpaEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

/** Append-only — chỉ dùng save(), không có delete/update method. */
public interface KocAuditLogJpaRepository extends JpaRepository<KocAuditLogJpaEntity, UUID> {
}
