package com.influencer.koc.core.domain.exception;

/** Lý do không verify được bài của platform — message là reason code (NO_xxx). */
public class SocialVerificationException extends DomainException {

    public SocialVerificationException(String reason) {
        super(reason);
    }
}
