package com.influencer.koc.infra.persistence.entity;

import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;
import jakarta.persistence.EntityListeners;
import com.influencer.koc.core.domain.model.KocAuditEventType;
import com.influencer.koc.core.domain.model.KocAuditLog;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

/**
 * JPA entity cho bảng koc_audit_log (Liquibase changeset 010) — append-only:
 * adapter chỉ save, không bao giờ update/delete.
 */
@Entity
@Table(name = "koc_audit_log")
@EntityListeners(AuditingEntityListener.class)
public class KocAuditLogJpaEntity {

    // ----- 4 cột audit (Spring Data JPA auditing, JpaAuditingConfig) -----
    @CreatedDate
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;
    @CreatedBy
    @Column(name = "created_by", updatable = false)
    private UUID createdBy;
    @LastModifiedDate
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
    @LastModifiedBy
    @Column(name = "updated_by")
    private UUID updatedBy;


    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "koc_id")
    private UUID kocId;

    @Column(name = "entity_type", nullable = false, length = 32)
    private String entityType;

    @Column(name = "entity_id")
    private UUID entityId;

    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false, length = 64)
    private KocAuditEventType eventType;

    @Column(name = "status_from", length = 32)
    private String statusFrom;

    @Column(name = "status_to", length = 32)
    private String statusTo;

    @Column(name = "actor_id")
    private UUID actorId;

    @Column(name = "payload_summary", columnDefinition = "text")
    private String payloadSummary;

    @Column(name = "occurred_at", nullable = false)
    private LocalDateTime occurredAt;

    protected KocAuditLogJpaEntity() {
    }

    public static KocAuditLogJpaEntity from(KocAuditLog log) {
        KocAuditLogJpaEntity entity = new KocAuditLogJpaEntity();
        entity.id = log.getId();
        entity.kocId = log.getKocId();
        entity.entityType = log.getEntityType();
        entity.entityId = log.getEntityId();
        entity.eventType = log.getEventType();
        entity.statusFrom = log.getStatusFrom();
        entity.statusTo = log.getStatusTo();
        entity.actorId = log.getActorId();
        entity.payloadSummary = log.getPayloadSummary();
        entity.occurredAt = LocalDateTime.ofInstant(log.getOccurredAt(), ZoneOffset.UTC);
        return entity;
    }
}
