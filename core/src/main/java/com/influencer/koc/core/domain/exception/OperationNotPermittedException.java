package com.influencer.koc.core.domain.exception;

/** Thao tác bị từ chối vì thiếu quyền/không đúng chủ sở hữu (KOC_002, HTTP 403). */
public class OperationNotPermittedException extends DomainException {

    public OperationNotPermittedException(String message) {
        super(message);
    }
}
