package com.influencer.koc.core.domain.exception;

/** Không tìm thấy hồ sơ KOC (KOC_001, HTTP 404). */
public class KocProfileNotFoundException extends DomainException {

    public KocProfileNotFoundException(String message) {
        super(message);
    }
}
