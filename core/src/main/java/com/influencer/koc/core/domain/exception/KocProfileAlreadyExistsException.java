package com.influencer.koc.core.domain.exception;

/** Mỗi tài khoản chỉ có 1 hồ sơ KOC (KOC_003, HTTP 409) — kể cả race ở DB. */
public class KocProfileAlreadyExistsException extends DomainException {

    public KocProfileAlreadyExistsException() {
        super("Mỗi tài khoản chỉ có 1 hồ sơ KOC");
    }
}
