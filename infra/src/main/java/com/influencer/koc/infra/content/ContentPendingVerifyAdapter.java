package com.influencer.koc.infra.content;

import com.influencer.koc.core.application.port.out.PendingFinalVerifyPort;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.Map;
import java.util.UUID;

/**
 * R9 — gọi content-service: GET /api/v1/internal/posts/pending-final-verify?kocId=...
 * + Content-Internal-Secret header.
 */
@Component
public class ContentPendingVerifyAdapter implements PendingFinalVerifyPort {

    private final RestClient restClient;

    public ContentPendingVerifyAdapter(
            @Value("${app.content.base-url}") String contentBaseUrl,
            @Value("${app.content.internal-secret}") String contentInternalSecret) {
        if (contentBaseUrl == null || contentBaseUrl.isBlank()) {
            throw new IllegalStateException("app.content.base-url is required");
        }
        if (contentInternalSecret == null || contentInternalSecret.isBlank()) {
            throw new IllegalStateException("app.content.internal-secret is required");
        }
        this.restClient = RestClient.builder()
                .baseUrl(contentBaseUrl)
                .defaultHeader(HttpHeaders.AUTHORIZATION, contentInternalSecret)
                .build();
    }

    @Override
    public boolean hasPending(UUID kocId) {
        try {
            @SuppressWarnings("rawtypes")
            ResponseEntity<Map> resp = restClient.get()
                    .uri("/api/v1/internal/posts/pending-final-verify?kocId={kocId}", kocId)
                    .retrieve()
                    .toEntity(Map.class);
            Map<String, Boolean> body = resp.getBody();
            return body != null && Boolean.TRUE.equals(body.get("hasPending"));
        } catch (Exception e) {
            throw new IllegalStateException("Không gọi được content-service kiểm tra pending final-verify", e);
        }
    }
}