package com.influencer.koc.core.domain.model;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Bản ghi audit KOC — append-only (chỉ factory `append`, không method sửa/xóa).
 * Style theo kyc_audit_log (kyc-service) / audit_logs (ERD mục 10, NFR Audit Trails).
 *
 * @param entityType     loại resource bị tác động: KOC_PROFILE / SOCIAL_ACCOUNT / TAX_PROFILE
 * @param entityId       id resource bị tác động
 * @param kocId          hồ sơ KOC liên quan — null = event toàn cục (system/ADMIN)
 * @param payloadSummary JSON tóm tắt KHÔNG PII (platform, handle, followers…) — token/KYC hash tuyệt đối không nằm đây
 */
public class KocAuditLog {

    public static final String ENTITY_KOC_PROFILE = "KOC_PROFILE";
    public static final String ENTITY_SOCIAL_ACCOUNT = "SOCIAL_ACCOUNT";
    public static final String ENTITY_SOCIAL_PLATFORM = "SOCIAL_PLATFORM";
    public static final String ENTITY_TAX_PROFILE = "TAX_PROFILE";
    public static final String ENTITY_PAYOUT_ACCOUNT = "PAYOUT_ACCOUNT";

    private final UUID id;
    private final UUID kocId;
    private final String entityType;
    private final UUID entityId;
    private final KocAuditEventType eventType;
    private final String statusFrom;
    private final String statusTo;
    private final UUID actorId;
    private final String payloadSummary;
    private final Instant occurredAt;

    private KocAuditLog(UUID id, UUID kocId, String entityType, UUID entityId,
                        KocAuditEventType eventType, String statusFrom, String statusTo,
                        UUID actorId, String payloadSummary, Instant occurredAt) {
        this.id = Objects.requireNonNull(id, "id");
        this.kocId = kocId;
        this.entityType = Objects.requireNonNull(entityType, "entityType");
        this.entityId = entityId;
        this.eventType = Objects.requireNonNull(eventType, "eventType");
        this.statusFrom = statusFrom;
        this.statusTo = statusTo;
        this.actorId = actorId;
        this.payloadSummary = payloadSummary;
        this.occurredAt = Objects.requireNonNull(occurredAt, "occurredAt");
    }

    public static KocAuditLog append(UUID kocId, String entityType, UUID entityId,
                                     KocAuditEventType eventType, String statusFrom, String statusTo,
                                     UUID actorId, String payloadSummary, Instant occurredAt) {
        return new KocAuditLog(UUID.randomUUID(), kocId, entityType, entityId, eventType,
                statusFrom, statusTo, actorId, payloadSummary, occurredAt);
    }

    /** Ghép JSON một tầng từ cặp key/value — service dựng summary không PII.
     * Giá trị null/blank bị bỏ qua để summary gọn. */
    public static String json(Object... keyValuePairs) {
        List<Object> pairs = new ArrayList<>();
        for (int i = 0; i + 1 < keyValuePairs.length; i += 2) {
            Object key = keyValuePairs[i];
            Object value = keyValuePairs[i + 1];
            if (key != null && value != null && !String.valueOf(value).isBlank()) {
                pairs.add(key);
                pairs.add(String.valueOf(value));
            }
        }
        if (pairs.isEmpty()) {
            return null;
        }
        StringBuilder sb = new StringBuilder("{");
        for (int i = 0; i < pairs.size(); i += 2) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append('"').append(pairs.get(i)).append("\":\"").append(pairs.get(i + 1)).append('"');
        }
        return sb.append('}').toString();
    }

    public UUID getId() {
        return id;
    }

    public UUID getKocId() {
        return kocId;
    }

    public String getEntityType() {
        return entityType;
    }

    public UUID getEntityId() {
        return entityId;
    }

    public KocAuditEventType getEventType() {
        return eventType;
    }

    public String getStatusFrom() {
        return statusFrom;
    }

    public String getStatusTo() {
        return statusTo;
    }

    public UUID getActorId() {
        return actorId;
    }

    public String getPayloadSummary() {
        return payloadSummary;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }
}
