package com.influencer.koc.core.domain.exception;

/** Yêu cầu không hợp lệ ở mức nghiệp vụ (REQ_003, HTTP 400). */
public class BadRequestException extends DomainException {

    public BadRequestException(String message) {
        super(message);
    }
}
