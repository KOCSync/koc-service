package com.influencer.koc.infra.identity;

import com.influencer.koc.core.application.port.out.IdentityLinkPort;
import com.influencer.koc.core.domain.exception.IdentityLinkException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;

/**
 * PUT {identity}/api/v1/internal/users/{userId}/koc-profile — giống business-service gắn business_profile_id.
 * Header X-Internal-Secret = IDENTITY_INTERNAL_SECRET (cùng 1 giá trị internal secret của hệ thống).
 */
@Component
public class IdentityLinkAdapter implements IdentityLinkPort {

    private final RestClient client;
    private final String internalSecret;

    public IdentityLinkAdapter(@Value("${app.identity.base-url}") String baseUrl,
                               @Value("${app.identity.internal-secret:}") String internalSecret) {
        if (internalSecret == null || internalSecret.length() < 16) {
            throw new IllegalStateException(
                    "app.identity.internal-secret (IDENTITY_INTERNAL_SECRET) bắt buộc, tối thiểu 16 ký tự");
        }
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(3));
        factory.setReadTimeout(Duration.ofSeconds(5));
        this.client = RestClient.builder().baseUrl(baseUrl).requestFactory(factory).build();
        this.internalSecret = internalSecret;
    }

    @Override
    public void linkKocProfile(UUID userId, UUID kocProfileId) {
        try {
            client.put()
                    .uri("/api/v1/internal/users/{id}/koc-profile", userId)
                    .header("X-Internal-Secret", internalSecret)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("kocProfileId", kocProfileId))
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientResponseException e) {
            throw new IdentityLinkException(
                    "Không gắn được hồ sơ KOC vào tài khoản (identity trả " + e.getStatusCode().value()
                            + ") — vui lòng tạo lại hồ sơ", e);
        } catch (RestClientException e) {
            throw new IdentityLinkException(
                    "identity-service không khả dụng để gắn hồ sơ KOC — vui lòng thử lại", e);
        }
    }
}
