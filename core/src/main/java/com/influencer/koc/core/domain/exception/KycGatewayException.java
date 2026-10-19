package com.influencer.koc.core.domain.exception;

/**
 * Lỗi gọi kyc-service qua internal API — kèm HTTP status + mã lỗi từ remote
 * để api layer map đúng contract (409 KYC_001, 404, 403, ...).
 */
public class KycGatewayException extends DomainException {

    private final Integer httpStatus;
    private final String remoteCode;

    public KycGatewayException(String message, Integer httpStatus, String remoteCode) {
        super(message);
        this.httpStatus = httpStatus;
        this.remoteCode = remoteCode;
    }

    public Integer getHttpStatus() {
        return httpStatus;
    }

    public String getRemoteCode() {
        return remoteCode;
    }
}
