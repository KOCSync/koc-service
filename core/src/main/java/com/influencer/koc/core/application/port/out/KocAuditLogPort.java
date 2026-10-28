package com.influencer.koc.core.application.port.out;

import com.influencer.koc.core.domain.model.KocAuditLog;

/** Outbound append-only cho koc_audit_log — chỉ append, không update/delete. */
public interface KocAuditLogPort {

    void append(KocAuditLog log);
}
