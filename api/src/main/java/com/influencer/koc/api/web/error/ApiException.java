package com.influencer.koc.api.web.error;

/**
 * Exception mang mã lỗi HTTP — GlobalExceptionHandler tự ghi message vào response.
 * (Không cần extends RuntimeException specific subclass cho từng mã như service cũ:
 * các domain exception ở core sẽ được map bằng Map<Class, ErrorCode>.)
 */
public class ApiException extends RuntimeException {

    private final ErrorCode errorCode;

    public ApiException(ErrorCode errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }
}
