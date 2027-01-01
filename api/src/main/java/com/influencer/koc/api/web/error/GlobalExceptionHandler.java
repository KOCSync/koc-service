package com.influencer.koc.api.web.error;

import com.influencer.koc.core.domain.exception.BadRequestException;
import com.influencer.koc.core.domain.exception.KocProfileAlreadyExistsException;
import com.influencer.koc.core.domain.exception.KocProfileNotFoundException;
import com.influencer.koc.core.domain.exception.IdentityLinkException;
import com.influencer.koc.core.domain.exception.KycGatewayException;
import com.influencer.koc.core.domain.exception.OperationNotPermittedException;
import com.influencer.koc.core.domain.exception.SocialAccountAlreadyLinkedException;
import com.influencer.koc.core.domain.exception.SocialAccountNotFoundException;
import com.influencer.koc.core.domain.exception.SocialVerificationException;
import com.influencer.koc.core.domain.exception.TaxProfileNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Ánh xạ exception -> body lỗi thống nhất, giữ nguyên contract cũ
 * {timestamp, code, status, error, message[, errors]} + enum ErrorCode.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    private static final Map<Class<?>, ErrorCode> STATUS_BY_EXCEPTION = new LinkedHashMap<>();

    static {
        STATUS_BY_EXCEPTION.put(KocProfileNotFoundException.class, ErrorCode.KOC_001);
        STATUS_BY_EXCEPTION.put(TaxProfileNotFoundException.class, ErrorCode.KOC_001);
        STATUS_BY_EXCEPTION.put(OperationNotPermittedException.class, ErrorCode.KOC_002);
        STATUS_BY_EXCEPTION.put(KocProfileAlreadyExistsException.class, ErrorCode.KOC_003);
        STATUS_BY_EXCEPTION.put(SocialAccountAlreadyLinkedException.class, ErrorCode.KOC_003);
        STATUS_BY_EXCEPTION.put(SocialAccountNotFoundException.class, ErrorCode.KOC_004);
        STATUS_BY_EXCEPTION.put(BadRequestException.class, ErrorCode.REQ_003);
        STATUS_BY_EXCEPTION.put(SocialVerificationException.class, ErrorCode.KOC_006);
        STATUS_BY_EXCEPTION.put(IdentityLinkException.class, ErrorCode.SYS_002);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidation(MethodArgumentNotValidException ex) {
        Map<String, String> errors = new LinkedHashMap<>();
        for (FieldError fieldError : ex.getBindingResult().getFieldErrors()) {
            errors.putIfAbsent(fieldError.getField(), fieldError.getDefaultMessage());
        }
        ErrorCode errorCode = ErrorCode.REQ_001;
        return build(errorCode, "Validation failed", errors);
    }

    @ExceptionHandler({HttpMessageNotReadableException.class,
            MissingServletRequestParameterException.class,
            MissingServletRequestPartException.class,
            MissingRequestHeaderException.class,
            MethodArgumentTypeMismatchException.class,
            MultipartException.class})
    public ResponseEntity<ErrorResponse> handleMalformed(Exception ex, HttpServletRequest request) {
        return build(ErrorCode.REQ_002, "Malformed request: " + request.getRequestURI(), null);
    }

    /** Lớp con của MultipartException — tách riêng để client biết lỗi do file quá lớn. */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ErrorResponse> handleMaxUpload(MaxUploadSizeExceededException ex) {
        return build(ErrorCode.REQ_008, "File tải lên vượt quá dung lượng cho phép", null);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ErrorResponse> handleMethodNotSupported(HttpRequestMethodNotSupportedException ex) {
        ResponseEntity<ErrorResponse> response = build(ErrorCode.REQ_005, "Method " + ex.getMethod() + " không được hỗ trợ", null);
        if (ex.getSupportedHttpMethods() == null || ex.getSupportedHttpMethods().isEmpty()) {
            return response;
        }
        return ResponseEntity.status(response.getStatusCode())
                .allow(ex.getSupportedHttpMethods().toArray(org.springframework.http.HttpMethod[]::new))
                .body(response.getBody());
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ErrorResponse> handleMediaTypeNotSupported(HttpMediaTypeNotSupportedException ex) {
        return build(ErrorCode.REQ_006, "Content-Type không được hỗ trợ: " + ex.getContentType(), null);
    }

    @ExceptionHandler({NoResourceFoundException.class, NoHandlerFoundException.class})
    public ResponseEntity<ErrorResponse> handleNoRoute(Exception ex, HttpServletRequest request) {
        return build(ErrorCode.REQ_007, "Không tìm thấy đường dẫn: " + request.getRequestURI(), null);
    }

    /** Giữ status + reason của ResponseStatusException (không rơi vào SYS_001). */
    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ErrorResponse> handleResponseStatus(ResponseStatusException ex) {
        int status = ex.getStatusCode().value();
        ErrorCode mapped = switch (status) {
            case 400 -> ErrorCode.REQ_003;
            case 403 -> ErrorCode.KOC_002;
            case 404 -> ErrorCode.KOC_001;
            case 405 -> ErrorCode.REQ_005;
            case 409 -> ErrorCode.KOC_003;
            case 415 -> ErrorCode.REQ_006;
            case 422 -> ErrorCode.REQ_004;
            case 502 -> ErrorCode.SYS_002;
            case 503 -> ErrorCode.SYS_003;
            case 504 -> ErrorCode.SYS_004;
            default -> null;
        };
        String message = ex.getReason() != null ? ex.getReason() : ex.getMessage();
        if (mapped != null) {
            return build(mapped, message, null);
        }
        HttpStatus resolved = HttpStatus.resolve(status);
        String code = status >= 500 ? ErrorCode.SYS_001.getCode() : ErrorCode.REQ_003.getCode();
        ErrorResponse body = new ErrorResponse(LocalDateTime.now(), code, status,
                resolved != null ? resolved.getReasonPhrase() : "Error", message, null);
        return ResponseEntity.status(ex.getStatusCode()).headers(ex.getHeaders()).body(body);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ErrorResponse> handleAccessDenied(AccessDeniedException ex) {
        return build(ErrorCode.KOC_002, "Access Denied", null);
    }

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ErrorResponse> handleApi(ApiException ex) {
        return build(ex.getErrorCode(), ex.getMessage(), null);
    }

    /** Lỗi từ kyc-service — giữ nguyên mã lỗi remote (409 KYC_001, 404, 403, ...). */
    @ExceptionHandler(KycGatewayException.class)
    public ResponseEntity<ErrorResponse> handleKycGateway(KycGatewayException ex) {
        ErrorCode errorCode = switch (ex.getRemoteCode() == null ? "" : ex.getRemoteCode()) {
            case "KYC_001" -> ErrorCode.KYC_001;
            case "KOC_001" -> ErrorCode.KOC_001;
            case "KOC_002" -> ErrorCode.KOC_002;
            case "KOC_003" -> ErrorCode.KOC_003;
            case "REQ_003" -> ErrorCode.REQ_003;
            default -> switch (ex.getHttpStatus() == null ? 0 : ex.getHttpStatus()) {
                case 400 -> ErrorCode.REQ_003;
                case 403 -> ErrorCode.KOC_002;
                case 404 -> ErrorCode.KOC_001;
                case 409 -> ErrorCode.KYC_001;
                case 502 -> ErrorCode.SYS_002;
                case 503 -> ErrorCode.SYS_003;
                case 504 -> ErrorCode.SYS_004;
                default -> ErrorCode.SYS_001;
            };
        };
        return build(errorCode, ex.getMessage(), null);
    }

    /** Lỗi dữ liệu từ DB không phải trùng lặp (adapter đã dịch lỗi trùng sang KOC_003). */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ErrorResponse> handleDataIntegrity(DataIntegrityViolationException ex,
                                                             HttpServletRequest request) {
        log.warn("Data integrity violation on {} {}: {}", request.getMethod(), request.getRequestURI(),
                ex.getMostSpecificCause().getMessage());
        return build(ErrorCode.REQ_004, "Dữ liệu không hợp lệ (quá dài hoặc sai định dạng), kiểm tra lại các trường", null);
    }

    @ExceptionHandler(Throwable.class)
    public ResponseEntity<ErrorResponse> handleAny(Throwable ex, HttpServletRequest request) {
        ErrorCode errorCode = STATUS_BY_EXCEPTION.entrySet().stream()
                .filter(entry -> entry.getKey().isAssignableFrom(ex.getClass()))
                .map(Map.Entry::getValue)
                .findFirst()
                .orElse(null);

        if (errorCode != null) {
            return build(errorCode, ex.getMessage(), null);
        }

        // Lỗi không xác định: log chi tiết, trả SYS_001 + message generic (giống cũ).
        log.error("Unhandled exception on {} {}", request.getMethod(), request.getRequestURI(), ex);
        return build(ErrorCode.SYS_001, "Internal server error", null);
    }

    private ResponseEntity<ErrorResponse> build(ErrorCode errorCode, String message,
                                                Map<String, String> errors) {
        ErrorResponse body = errors == null
                ? ErrorResponse.of(LocalDateTime.now(), errorCode, message)
                : ErrorResponse.of(LocalDateTime.now(), errorCode, message, errors);
        return ResponseEntity.status(HttpStatus.valueOf(errorCode.getStatus().value())).body(body);
    }
}
