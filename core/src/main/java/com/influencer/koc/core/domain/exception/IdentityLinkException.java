package com.influencer.koc.core.domain.exception;

/** Tạo hồ sơ KOC xong nhưng không gắn được koc_profile_id ở identity-service → hồ sơ đã được huỷ, tạo lại. */
public class IdentityLinkException extends DomainException {

    public IdentityLinkException(String message, Throwable cause) {
        super(message);
        initCause(cause);
    }
}
