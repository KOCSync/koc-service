package com.influencer.koc.core.domain.model;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

/** KocAuditLog — append-only: chỉ factory append, không method sửa/xóa. */
class KocAuditLogTest {

    @Test
    void append_ganDayDuCacField() {
        Instant at = Instant.now();
        UUID kocId = UUID.randomUUID();
        UUID entityId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();

        KocAuditLog log = KocAuditLog.append(kocId, KocAuditLog.ENTITY_SOCIAL_ACCOUNT,
                entityId, KocAuditEventType.OAUTH_COMPLETED, "SELF_REPORTED", "OAUTH_TIKTOK",
                actorId, KocAuditLog.json("platform", "TIKTOK"), at);

        assertThat(log.getId()).isNotNull();
        assertThat(log.getKocId()).isEqualTo(kocId);
        assertThat(log.getEntityType()).isEqualTo("SOCIAL_ACCOUNT");
        assertThat(log.getEntityId()).isEqualTo(entityId);
        assertThat(log.getEventType()).isEqualTo(KocAuditEventType.OAUTH_COMPLETED);
        assertThat(log.getStatusFrom()).isEqualTo("SELF_REPORTED");
        assertThat(log.getStatusTo()).isEqualTo("OAUTH_TIKTOK");
        assertThat(log.getActorId()).isEqualTo(actorId);
        assertThat(log.getOccurredAt()).isEqualTo(at);
    }

    @Test
    void append_kocId_entityId_actorId_nullDuocChapNhan_systemEvent() {
        KocAuditLog log = KocAuditLog.append(null, KocAuditLog.ENTITY_KOC_PROFILE,
                UUID.randomUUID(), KocAuditEventType.PROFILE_DELETED, null, null, null,
                null, Instant.now());

        assertThat(log.getKocId()).isNull();
        assertThat(log.getActorId()).isNull();
        assertThat(log.getPayloadSummary()).isNull();
    }

    @Test
    void append_thieuBatBuoc_throwsNPE() {
        assertThatNullPointerException().isThrownBy(() ->
                KocAuditLog.append(null, null, null, KocAuditEventType.ERROR, null, null, null, null, Instant.now()));
        assertThatNullPointerException().isThrownBy(() ->
                KocAuditLog.append(null, KocAuditLog.ENTITY_KOC_PROFILE, null, null, null, null, null, null, Instant.now()));
        assertThatNullPointerException().isThrownBy(() ->
                KocAuditLog.append(null, KocAuditLog.ENTITY_KOC_PROFILE, null, KocAuditEventType.ERROR, null, null, null, null, null));
    }

    @Test
    void json_dungDinhDang_motTang_boGiaTriNull() {
        assertThat(KocAuditLog.json("platform", "TIKTOK", "followersCount", 1500, "flag", true))
                .isEqualTo("{\"platform\":\"TIKTOK\",\"followersCount\":\"1500\",\"flag\":\"true\"}");
        // giá trị null/blank bị bỏ — tránh chuỗi "null" rác trong summary
        assertThat(KocAuditLog.json("category", null, "location", " "))
                .isNull();
        assertThat(KocAuditLog.json())
                .isNull();
    }
}
