package com.influencer.koc.api.web;

import com.influencer.koc.core.application.service.KocProfileManagementService;
import com.influencer.koc.core.application.port.out.KocProfileRepositoryPort;
import com.influencer.koc.core.application.port.out.KycGatewayPort;
import com.influencer.koc.core.application.port.out.SocialAccountRepositoryPort;
import com.influencer.koc.core.domain.exception.BadRequestException;
import com.influencer.koc.core.domain.exception.KocProfileNotFoundException;
import com.influencer.koc.core.domain.exception.OperationNotPermittedException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;
import java.util.UUID;

/**
 * Endpoint nội bộ cho content-service: đổi userId (JWT sub) → kocProfileId,
 * dùng khi KOC xác nhận nhận hàng (FR-10) — shipment lưu koc_profiles.id
 * nhưng JWT chỉ có identity.users.id.
 *
 * <p>Không JWT — chỉ nhận {@code X-Internal-Secret} = secret của koc
 * ({@code KOC_INTERNAL_SECRET}, caller gửi kèm khi gọi).</p>
 */
@RestController
@RequestMapping("/api/v1/internal")
public class InternalProfileController {

    private final KocProfileRepositoryPort profiles;
    private final byte[] internalSecret;
    private final KocProfileManagementService profileManagement;
    private final SocialAccountRepositoryPort socialAccounts;
    private final KycGatewayPort kycGateway;
    private final com.influencer.koc.core.application.port.in.ManagePayoutAccountUseCase payoutAccounts;

    public InternalProfileController(KocProfileRepositoryPort profiles,
                                     KocProfileManagementService profileManagement,
                                     SocialAccountRepositoryPort socialAccounts,
                                     KycGatewayPort kycGateway,
                                     com.influencer.koc.core.application.port.in.ManagePayoutAccountUseCase payoutAccounts,
                                     @Value("${app.internal.secret}") String internalSecret) {
        if (internalSecret == null || internalSecret.isEmpty()) {
            // Fail-fast: thiếu secret thì internal endpoint mở toang — không cho khởi động.
            throw new IllegalStateException(
                    "app.internal.secret (KOC_INTERNAL_SECRET) is required for internal endpoints");
        }
        this.profiles = profiles;
        this.profileManagement = profileManagement;
        this.socialAccounts = socialAccounts;
        this.kycGateway = kycGateway;
        this.payoutAccounts = payoutAccounts;
        this.internalSecret = internalSecret.getBytes(StandardCharsets.UTF_8);
    }

    /**
     * Campaign checks current identity approval and profile/social eligibility before inviting.
     */
    @GetMapping("/koc-profiles/{id}/eligibility")
    public Map<String, Object> eligibility(@PathVariable UUID id,
                                           @RequestHeader(name = "X-Internal-Secret", required = false)
                                           String secret) {
        assertSecret(secret);
        var profile = profiles.findById(id)
                .orElseThrow(() -> new KocProfileNotFoundException(id.toString()));
        var accounts = socialAccounts.findByKocId(id);
        boolean approved = kycGateway.getRecord(id)
                .filter(record -> "APPROVED".equals(record.status())).isPresent();
        return Map.of(
                "kocId", id,
                "profileCompleted", profile.isProfileCompleted(),
                "verifiedSocialAccounts", accounts.stream().filter(a -> a.getVerifiedAt() != null).count(),
                "eligibleForInvitation", approved && profile.isEligibleForInvitation(accounts));
    }

    @GetMapping("/koc-profiles/by-user-id/{userId}")
    public Map<String, Object> byUserId(@PathVariable UUID userId,
                                        @RequestHeader(name = "X-Internal-Secret", required = false)
                                        String secret) {
        assertSecret(secret);
        var profile = profiles.findByUserId(userId)
                .orElseThrow(() -> new KocProfileNotFoundException("userId " + userId));
        return Map.of("kocId", profile.getId(), "code", profile.getCode());
    }

    /**
     * Tóm tắt hồ sơ KOC theo id (mã + họ tên) cho bảng "Bài đã đăng" của Business
     * ở content-service. Không lộ dữ liệu nhạy cảm.
     */
    @GetMapping("/koc-profiles/{id}/summary")
    public Map<String, Object> summary(@PathVariable UUID id,
                                       @RequestHeader(name = "X-Internal-Secret", required = false)
                                       String secret) {
        assertSecret(secret);
        var profile = profiles.findById(id)
                .orElseThrow(() -> new KocProfileNotFoundException(id.toString()));
        return Map.of(
                "kocId", profile.getId(),
                "code", profile.getCode() == null ? "" : profile.getCode(),
                "fullName", profile.getFullName() == null ? "" : profile.getFullName());
    }

    /**
     * Tra c&#x1B0;u KOC profile theo code (mã h&#x1ED3; s&#x1A1;).
     * Dùng cho campaign-service và các internal service khác.
     */
    @GetMapping("/koc-profiles/by-code/{code}")
    public Map<String, Object> findByCode(@PathVariable String code,
                                            @RequestHeader(name = "X-Internal-Secret", required = false)
                                            String secret) {
        assertSecret(secret);
        var profile = profiles.findByCode(code)
                .orElseThrow(() -> new KocProfileNotFoundException("code " + code));
        return Map.of(
                "id", profile.getId().toString(),
                "fullName", profile.getFullName());
    }

    /**
     * Chống gian lận — content-service báo kết quả final-verify:
     * pass → cộng điểm theo engagement, fail → trừ. Response = điểm mới.
     */
    @PutMapping("/koc-profiles/{kocId}/reputation")
    public Map<String, Object> updateReputation(@PathVariable UUID kocId,
                                                @RequestBody Map<String, Object> body,
                                                @RequestHeader(name = "X-Internal-Secret", required = false)
                                                String secret) {
        assertSecret(secret);
        // passed bắt buộc true/false: thiếu hoặc sai không được hiểu ngầm là FAIL (trừ điểm oan).
        // content-service (KocReputationAdapter) gửi passed là boolean JSON và engagementRate là chuỗi;
        // vẫn nhận chuỗi "true"/"false" và số JSON cho engagementRate. Body là Map<String, Object> nên
        // không đi qua luật chặn số/boolean → String của StrictJsonMvcConfig.
        Object passedValue = body.get("passed");
        String rawPassed = scalarText(passedValue, "passed bắt buộc và phải là true/false");
        boolean passed;
        if (passedValue instanceof Boolean b) {
            passed = b;
        } else if (rawPassed != null && "true".equalsIgnoreCase(rawPassed.trim())) {
            passed = true;
        } else if (rawPassed != null && "false".equalsIgnoreCase(rawPassed.trim())) {
            passed = false;
        } else {
            throw new BadRequestException("passed bắt buộc và phải là true/false");
        }
        // engagementRate tuỳ chọn (rỗng = không có); có gửi thì phải là số thập phân hợp lệ.
        java.math.BigDecimal rate = null;
        Object rateValue = body.get("engagementRate");
        if (rateValue instanceof Boolean) {
            throw new BadRequestException("engagementRate phải là số thập phân hợp lệ (dấu chấm)");
        }
        String raw = scalarText(rateValue, "engagementRate phải là số thập phân hợp lệ (dấu chấm)");
        if (raw != null && !raw.isBlank()) {
            try {
                rate = new java.math.BigDecimal(raw.trim());
            } catch (NumberFormatException e) {
                throw new BadRequestException("engagementRate phải là số thập phân hợp lệ (dấu chấm)");
            }
            // Chặn số mũ khổng lồ (vd. 1e999999999) — phép chia scale 2 ở domain sẽ treo CPU/RAM.
            if (rate.precision() - rate.scale() > 18 || rate.scale() > 18) {
                throw new BadRequestException("engagementRate vượt giới hạn cho phép");
            }
        }
        var profile = profileManagement.updateReputation(kocId, rate, passed);
        return Map.of(
                "kocId", profile.getId().toString(),
                "reputationScore", profile.getReputationScore().toPlainString());
    }

    /** Giá trị vô hướng (chuỗi/số/boolean) → chuỗi; object/list → 400 REQ_002 (sai kiểu). null giữ null. */
    private static String scalarText(Object value, String message) {
        if (value == null) {
            return null;
        }
        if (value instanceof String || value instanceof Number || value instanceof Boolean) {
            return value.toString();
        }
        throw new org.springframework.http.converter.HttpMessageNotReadableException(
                message, (org.springframework.http.HttpInputMessage) null);
    }

    /**
     * payment-service: tài khoản nhận thù lao của KOC để chi PayOS. 404 khi KOC chưa khai.
     * Không log số tài khoản.
     */
    @GetMapping("/koc-profiles/{id}/payout-account")
    public org.springframework.http.ResponseEntity<Map<String, String>> payoutAccount(
            @PathVariable UUID id, @RequestHeader(name = "X-Internal-Secret", required = false) String secret) {
        assertSecret(secret);
        return payoutAccounts.findByKocId(id)
                .map(a -> org.springframework.http.ResponseEntity.ok(Map.of(
                        "bankBin", a.getBankBin(),
                        "accountNumber", a.getAccountNumber(),
                        "accountHolderName", a.getAccountHolderName())))
                .orElseGet(() -> org.springframework.http.ResponseEntity.notFound().build());
    }

    /** So sánh không theo thời gian (constant-time) để không dò được secret qua timing. */
    private void assertSecret(String secret) {
        if (secret == null
                || !MessageDigest.isEqual(internalSecret, secret.getBytes(StandardCharsets.UTF_8))) {
            throw new OperationNotPermittedException("Invalid internal secret");
        }
    }
}
