package com.influencer.koc.infra.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

@Entity
@Table(name = "retention_outbox")
public class RetentionOutboxJpaEntity {
    @Id @Column(name = "event_id") private UUID eventId;
    @Column(name = "aggregate_id", nullable = false) private UUID aggregateId;
    @Column(name = "routing_key", nullable = false) private String routingKey;
    @Column(nullable = false, columnDefinition = "text") private String payload;
    @Column(name = "occurred_at", nullable = false) private LocalDateTime occurredAt;
    @Column(name = "published_at") private LocalDateTime publishedAt;
    @Column(nullable = false) private int attempts;

    protected RetentionOutboxJpaEntity() { }

    public static RetentionOutboxJpaEntity profileDeleted(UUID kocId, Instant at) {
        RetentionOutboxJpaEntity event = new RetentionOutboxJpaEntity();
        event.eventId = UUID.randomUUID();
        event.aggregateId = kocId;
        event.routingKey = "koc.profile.deleted";
        event.occurredAt = LocalDateTime.ofInstant(at, ZoneOffset.UTC);
        event.payload = "{\"eventId\":\"" + event.eventId + "\",\"kocId\":\"" + kocId
                + "\",\"occurredAt\":\"" + at + "\"}";
        return event;
    }

    public UUID getEventId() { return eventId; }
    public String getRoutingKey() { return routingKey; }
    public String getPayload() { return payload; }
    public void markAttempt() { attempts++; }
    public void markPublished(Instant at) { publishedAt = LocalDateTime.ofInstant(at, ZoneOffset.UTC); }
}
