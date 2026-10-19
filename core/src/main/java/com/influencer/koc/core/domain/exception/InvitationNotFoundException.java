package com.influencer.koc.core.domain.exception;

/** Không tìm thấy invitation (hoặc không thuộc KOC gọi) — KOC_001, HTTP 404. */
public class InvitationNotFoundException extends DomainException {

    public InvitationNotFoundException(String message) {
        super(message);
    }
}
