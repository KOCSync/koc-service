package com.influencer.koc.infra.kyc;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.influencer.koc.core.application.port.out.KycGatewayPort;
import com.influencer.koc.core.domain.exception.KycGatewayException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

/**
 * HTTP client sang kyc-service (port 8088) — FILE DUY NHẤT chứa URL kyc-service.
 * Header X-Internal-Secret = secret CỦA kyc-service (KYC_INTERNAL_SECRET);
 * timeout 10s (verify gọi Didit đồng bộ, có thể chậm hơn call thường).
 */
@Component
public class KycServiceAdapter implements KycGatewayPort {
    private static final Logger log = LoggerFactory.getLogger(KycServiceAdapter.class);

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final byte[] internalSecret;
    private final RestClient client;

    public KycServiceAdapter(@Value("${app.kyc.base-url}") String kycBaseUrl,
                             @Value("${app.kyc.internal-secret}") String internalSecret) {
        if (internalSecret == null || internalSecret.isEmpty()) {
            throw new IllegalStateException(
                    "app.kyc.internal-secret (KYC_INTERNAL_SECRET) is required for kyc-service calls");
        }
        this.internalSecret = internalSecret.getBytes(StandardCharsets.UTF_8);
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(5));
        requestFactory.setReadTimeout(Duration.ofSeconds(60)); // Document, liveness and face match run sequentially.
        this.client = RestClient.builder()
                .baseUrl(kycBaseUrl)
                .defaultHeader("X-Internal-Secret", internalSecret)
                .requestFactory(requestFactory)
                .build();
    }

    @Override
    public HostedSession startSession(UUID kocId) {
        try {
            HostedSession session = client.post().uri("/api/v1/internal/sessions/{kocId}", kocId)
                    .retrieve().body(HostedSession.class);
            if (session == null || (!"sandbox".equals(session.environment()) && !"live".equals(session.environment()))) {
                throw new KycGatewayException("Kết quả khởi tạo xác minh không hợp lệ. Vui lòng thử lại sau.", 502, "SYS_002");
            }
            String status = "sandbox".equals(session.environment()) ? "SANDBOX_" + session.status() : session.status();
            return new HostedSession(session.sessionId(), session.url(), session.environment(), status);
        } catch (RestClientResponseException unavailable) {
            int status = unavailable.getStatusCode().value();
            // Never log the response body, which may contain provider details or a resume URL.
            log.warn("Hosted KYC session request failed upstreamHttpStatus={} failureType={}",
                    status, unavailable.getClass().getSimpleName());
            if (status == 401) {
                throw new KycGatewayException("Dịch vụ xác minh chưa kết nối được. Vui lòng thử lại sau.", 502, "SYS_002");
            }
            throw new KycGatewayException("Chưa khởi tạo được phiên KYC. Vui lòng thử lại sau.", status, null);
        } catch (RestClientException unavailable) {
            log.warn("Hosted KYC session request failed failureType={}", unavailable.getClass().getSimpleName());
            throw new KycGatewayException("Dịch vụ xác minh tạm thời không kết nối được. Vui lòng thử lại sau.", 502, "SYS_002");
        }
    }

    @Override
    public Optional<KycRecord> getRecord(UUID kocId) {
        try {
            String body = client.get()
                    .uri("/api/v1/internal/records/{kocId}", kocId)
                    .retrieve()
                    .body(String.class);
            return parseRecord(body);
        } catch (RestClientResponseException e) {
            throw parseRemoteError(e);
        } catch (RestClientException e) {
            throw new IllegalStateException("khong goi duoc kyc-service: " + e.getMessage());
        }
    }

    @Override
    public KycRecord verify(UUID kocId, UUID userId, byte[] frontImage, byte[] backImage,
                            byte[] selfieImage) {
        MultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
        form.add("kocId", kocId.toString());
        if (userId != null) {
            form.add("userId", userId.toString());
        }
        form.add("front_image", file(frontImage, "front.jpg"));
        if (backImage != null && backImage.length > 0) {
            form.add("back_image", file(backImage, "back.jpg"));
        }
        form.add("selfie_image", file(selfieImage, "selfie.jpg"));
        try {
            String body = client.post()
                    .uri("/api/v1/internal/verifications")
                    .contentType(MediaType.MULTIPART_FORM_DATA)
                    .body(form)
                    .retrieve()
                    .body(String.class);
            return parseRecord(body)
                    .orElseThrow(() -> new IllegalStateException("kyc-service khong tra ve record"));
        } catch (RestClientResponseException e) {
            // Giữ đúng contract remote: parse {code, message} của kyc-service
            // (409 KYC_001 / 404 / ...) để GlobalExceptionHandler map tiếp.
            throw parseRemoteError(e);
        } catch (RestClientException e) {
            throw new IllegalStateException("khong goi duoc kyc-service verify: " + e.getMessage());
        }
    }

    private static KycGatewayException parseRemoteError(RestClientResponseException e) {
        String message = e.getResponseBodyAsString();
        String remoteCode = null;
        try {
            JsonNode node = MAPPER.readTree(message);
            if (node.hasNonNull("message")) {
                message = node.get("message").asText();
            }
            if (node.hasNonNull("code")) {
                remoteCode = node.get("code").asText();
            }
        } catch (Exception ignored) {
            // body không phải JSON lỗi chuẩn — giữ nguyên body đã truncate
        }
        if (message.length() > 300) {
            message = message.substring(0, 300);
        }
        return new KycGatewayException(message, e.getStatusCode().value(), remoteCode);
    }

    /** Body {kocId, status, decisionSummary, documentHash} — status null = chưa verify. */
    private static Optional<KycRecord> parseRecord(String body) {
        if (body == null || body.isBlank()) {
            return Optional.empty();
        }
        try {
            JsonNode node = MAPPER.readTree(body);
            JsonNode status = node.get("status");
            if (status == null || status.isNull()) {
                return Optional.empty();
            }
            return Optional.of(new KycRecord(
                    status.asText(),
                    textOrNull(node, "decisionSummary"),
                    textOrNull(node, "documentHash")));
        } catch (Exception e) {
            throw new IllegalStateException("kyc-service tra ve JSON khong hop le");
        }
    }

    private static String textOrNull(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? null : value.asText();
    }

    private static ByteArrayResource file(byte[] bytes, String filename) {
        return new ByteArrayResource(bytes) {
            @Override
            public String getFilename() {
                return filename;
            }
        };
    }

    private static String truncate(String value) {
        if (value == null) {
            return "";
        }
        return value.length() > 300 ? value.substring(0, 300) : value;
    }
}
