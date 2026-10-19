package com.influencer.koc.core.domain.exception;

/** Không tìm thấy hồ sơ thuế (KOC_001, HTTP 404). */
public class TaxProfileNotFoundException extends DomainException {

    public TaxProfileNotFoundException(String message) {
        super(message);
    }
}
