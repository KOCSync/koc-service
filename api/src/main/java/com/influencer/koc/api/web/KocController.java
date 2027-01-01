package com.influencer.koc.api.web;

import com.influencer.koc.api.security.TokenRoles;
import com.influencer.koc.api.web.dto.KocProfileCreateRequest;
import com.influencer.koc.api.web.dto.KocProfileResponse;
import com.influencer.koc.api.web.dto.KocProfileUpdateRequest;
import com.influencer.koc.core.application.port.in.GetKocProfileQuery;
import com.influencer.koc.core.application.port.in.GetSocialAccountQuery;
import com.influencer.koc.core.application.port.in.KocSearchCriteria;
import com.influencer.koc.core.application.port.in.ManageKocProfileUseCase;
import com.influencer.koc.core.application.port.out.KycGatewayPort;
import com.influencer.koc.core.domain.model.KocProfile;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Hồ sơ KOC — contract giữ nguyên; kycStatus aggregate từ kyc-service. */
@RestController
@RequestMapping("/api/v1/koc-profiles")
public class KocController {

    private static final String NOT_STARTED = "NOT_STARTED";
    /** kyc-service không gọi được — FE coi như chưa có thông tin KYC */
    private static final String KYC_UNAVAILABLE = "UNAVAILABLE";
    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(KocController.class);

    private final ManageKocProfileUseCase manageUseCase;
    private final GetKocProfileQuery getQuery;
    private final GetSocialAccountQuery socialQuery;
    private final KycGatewayPort kycGateway;

    public KocController(ManageKocProfileUseCase manageUseCase,
                         GetKocProfileQuery getQuery,
                         GetSocialAccountQuery socialQuery,
                         KycGatewayPort kycGateway) {
        this.manageUseCase = manageUseCase;
        this.getQuery = getQuery;
        this.socialQuery = socialQuery;
        this.kycGateway = kycGateway;
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('KOC', 'ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public KocProfileResponse create(@Valid @RequestBody KocProfileCreateRequest request,
                                     @AuthenticationPrincipal Jwt jwt) {
        KocProfile profile = manageUseCase.create(
                TokenRoles.userId(jwt),
                new ManageKocProfileUseCase.CreateCommand(
                        request.fullName(), request.bio(), request.category(),
                        request.location(), request.baseRate(), request.demographics(),
                        request.avatarUrl()));
        return toResponse(profile);
    }

    @GetMapping("/mine")
    @PreAuthorize("hasAnyRole('KOC', 'ADMIN')")
    public KocProfileResponse getMine(@AuthenticationPrincipal Jwt jwt) {
        return toResponse(getQuery.getMine(TokenRoles.userId(jwt)));
    }

    @PutMapping("/mine")
    @PreAuthorize("hasAnyRole('KOC', 'ADMIN')")
    public KocProfileResponse updateMine(@Valid @RequestBody KocProfileUpdateRequest request,
                                         @AuthenticationPrincipal Jwt jwt) {
        KocProfile profile = manageUseCase.updateMine(
                TokenRoles.userId(jwt),
                new ManageKocProfileUseCase.UpdateCommand(
                        request.fullName(), request.bio(), request.category(),
                        request.location(), request.baseRate(), request.demographics(),
                        request.avatarUrl()));
        return toResponse(profile);
    }

    /**
     * BUSINESS/ADMIN xem hồ sơ — avatarUrl chỉ trả cho chính chủ hoặc ADMIN,
     * caller khác nhận bản {@code stripSensitive()}.
     */
    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('BUSINESS', 'ADMIN')")
    public KocProfileResponse getById(@PathVariable UUID id,
                                      @AuthenticationPrincipal Jwt jwt) {
        KocProfileResponse response = toResponse(getQuery.getById(id));
        return canSeeAvatar(jwt, response.userId()) ? response : response.stripSensitive();
    }

    @GetMapping("/{id}/code")
    @PreAuthorize("hasAnyRole('ADMIN', 'MODERATOR')")
    public Map<String, String> getCode(@PathVariable UUID id) {
        return getQuery.getCodeById(id).map(code -> Map.of("code", code)).orElseGet(Map::of);
    }

    @GetMapping("/by-code/{code}")
    @PreAuthorize("hasAnyRole('ADMIN', 'MODERATOR')")
    public Map<String, UUID> getIdByCode(@PathVariable String code) {
        return Map.of("id", getQuery.getIdByCode(code));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id) {
        manageUseCase.delete(id);
    }

    /**
     * Search 2 giai đoạn — trả Page&lt;KocProfileResponse&gt; (Spring Page JSON
     * như service cũ: content/pageable/last/totalElements/...).
     */
    @GetMapping("/search")
    @PreAuthorize("hasAnyRole('BUSINESS', 'ADMIN')")
    public Page<KocProfileResponse> search(
            @RequestParam(required = false) String code,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) com.influencer.koc.core.domain.model.PlatformType platform,
            @RequestParam(required = false) Integer minFollowers,
            @RequestParam(required = false) Integer maxFollowers,
            @RequestParam(required = false) BigDecimal minEngagementRate,
            @RequestParam(required = false) String location,
            @RequestParam(required = false) BigDecimal maxBaseRate,
            @RequestParam(name = "demographicsKey", required = false) String demographicsKey,
            @RequestParam(name = "demographicsValue", required = false) String demographicsValue,
            @RequestParam(required = false) BigDecimal minReputation,
            @RequestParam(required = false) Boolean verifiedOnly,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @AuthenticationPrincipal Jwt jwt) {

        if (page < 0 || size < 1) {
            throw new com.influencer.koc.core.domain.exception.BadRequestException(
                    "page phải >= 0 và size phải >= 1");
        }
        KocSearchCriteria criteria = new KocSearchCriteria(
                code, category, platform, minFollowers, maxFollowers, minEngagementRate,
                location, maxBaseRate, demographicsKey, demographicsValue,
                minReputation, verifiedOnly);

        var result = getQuery.search(criteria, page, size);
        boolean seeAvatar = TokenRoles.isAdmin(jwt);
        var content = result.content().stream()
                .map(this::toResponse)
                .map(resp -> seeAvatar || canSeeAvatar(jwt, resp.userId()) ? resp : resp.stripSensitive())
                .toList();
        return new PageImpl<>(content, PageRequest.of(page, size), result.totalElements());
    }

    /**
     * Lấy ngẫu nhiên {@code limit} KOC (mặc định 10, tối đa 50) — cùng bộ lọc với /search.
     * Mỗi lần gọi ra danh sách khác nhau.
     */
    @GetMapping("/random")
    @PreAuthorize("hasAnyRole('BUSINESS', 'ADMIN')")
    public List<KocProfileResponse> random(
            @RequestParam(required = false) String code,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) com.influencer.koc.core.domain.model.PlatformType platform,
            @RequestParam(required = false) Integer minFollowers,
            @RequestParam(required = false) Integer maxFollowers,
            @RequestParam(required = false) BigDecimal minEngagementRate,
            @RequestParam(required = false) String location,
            @RequestParam(required = false) BigDecimal maxBaseRate,
            @RequestParam(name = "demographicsKey", required = false) String demographicsKey,
            @RequestParam(name = "demographicsValue", required = false) String demographicsValue,
            @RequestParam(required = false) BigDecimal minReputation,
            @RequestParam(required = false) Boolean verifiedOnly,
            @RequestParam(defaultValue = "10") int limit,
            @AuthenticationPrincipal Jwt jwt) {

        KocSearchCriteria criteria = new KocSearchCriteria(
                code, category, platform, minFollowers, maxFollowers, minEngagementRate,
                location, maxBaseRate, demographicsKey, demographicsValue,
                minReputation, verifiedOnly);

        boolean seeAvatar = TokenRoles.isAdmin(jwt);
        return getQuery.random(criteria, limit).stream()
                .map(this::toResponse)
                .map(resp -> seeAvatar || canSeeAvatar(jwt, resp.userId()) ? resp : resp.stripSensitive())
                .toList();
    }

    /** Avatar chỉ hiển thị cho chính chủ hồ sơ hoặc ADMIN. */
    private boolean canSeeAvatar(Jwt jwt, UUID profileUserId) {
        return TokenRoles.isAdmin(jwt) || TokenRoles.userId(jwt).equals(profileUserId);
    }

    /**
     * kycStatus aggregate từ kyc-service (source of truth) — chưa verify → NOT_STARTED.
     * Chỉ để HIỂN THỊ nên fail-open: kyc-service lỗi/chưa deploy thì vẫn trả hồ sơ (kycStatus UNAVAILABLE),
     * không làm hỏng GET/PUT hồ sơ, search, random. Các chỗ cần chặn (tax profile, eligibility nội bộ)
     * vẫn fail-closed như cũ.
     */
    private KocProfileResponse toResponse(KocProfile profile) {
        String kycStatus;
        try {
            kycStatus = kycGateway.getRecord(profile.getId())
                    .map(KycGatewayPort.KycRecord::status)
                    .filter(status -> status != null && !status.isBlank())
                    .orElse(NOT_STARTED);
        } catch (RuntimeException e) {
            log.warn("kyc-service không trả được trạng thái KYC cho KOC {}: {}", profile.getId(), e.getMessage());
            kycStatus = KYC_UNAVAILABLE;
        }
        return KocProfileResponse.of(profile, socialQuery.listByKocId(profile.getId()), kycStatus);
    }
}
