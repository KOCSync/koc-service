package com.influencer.koc.api.web.error;

import org.springframework.http.HttpStatus;

/**
 * Mã lỗi HTTP của koc-service — giữ nguyên contract cũ
 * + KYC_001 (Bước 3): phiên KYC đã terminal → 409.
 */
public enum ErrorCode {

    KOC_001("KOC_001", HttpStatus.NOT_FOUND, "Not Found"),
    KOC_002("KOC_002", HttpStatus.FORBIDDEN, "Forbidden"),
    KOC_003("KOC_003", HttpStatus.CONFLICT, "Conflict"),
    KOC_004("KOC_004", HttpStatus.NOT_FOUND, "Not Found"),
    KOC_005("KOC_005", HttpStatus.GONE, "Gone"),
    KOC_006("KOC_006", HttpStatus.UNPROCESSABLE_ENTITY, "Unprocessable Entity"),
    KYC_001("KYC_001", HttpStatus.CONFLICT, "Conflict"),
    REQ_001("REQ_001", HttpStatus.BAD_REQUEST, "Bad Request"),
    REQ_002("REQ_002", HttpStatus.BAD_REQUEST, "Bad Request"),
    REQ_003("REQ_003", HttpStatus.BAD_REQUEST, "Bad Request"),
    /** Dữ liệu không lưu được vào DB (quá dài, sai kiểu, ...) — trước đây bị báo nhầm thành 409. */
    REQ_004("REQ_004", HttpStatus.UNPROCESSABLE_ENTITY, "Unprocessable Entity"),
    /** Sai HTTP method cho đường dẫn đã có. */
    REQ_005("REQ_005", HttpStatus.METHOD_NOT_ALLOWED, "Method Not Allowed"),
    /** Content-Type không được hỗ trợ (vd. text/plain cho endpoint JSON). */
    REQ_006("REQ_006", HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Unsupported Media Type"),
    /** Đường dẫn không tồn tại. */
    REQ_007("REQ_007", HttpStatus.NOT_FOUND, "Not Found"),
    /** File upload vượt giới hạn multipart (spring.servlet.multipart.max-file-size / max-request-size). */
    REQ_008("REQ_008", HttpStatus.PAYLOAD_TOO_LARGE, "Payload Too Large"),
    SYS_001("SYS_001", HttpStatus.INTERNAL_SERVER_ERROR, "Internal Server Error"),
    /** Service phụ thuộc (identity, ...) lỗi / không gọi được. */
    SYS_002("SYS_002", HttpStatus.BAD_GATEWAY, "Bad Gateway"),
    SYS_003("SYS_003", HttpStatus.SERVICE_UNAVAILABLE, "Service Unavailable"),
    SYS_004("SYS_004", HttpStatus.GATEWAY_TIMEOUT, "Gateway Timeout");

    private final String code;
    private final HttpStatus status;
    private final String error;

    ErrorCode(String code, HttpStatus status, String error) {
        this.code = code;
        this.status = status;
        this.error = error;
    }

    public String getCode() {
        return code;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getError() {
        return error;
    }
}
