package com.influencer.koc.api.web;

import com.influencer.koc.api.security.TokenRoles;
import com.influencer.koc.api.web.dto.CreateSampleDeliveryRequest;
import com.influencer.koc.api.web.dto.ReportPostRequest;
import com.influencer.koc.api.web.dto.ReviewDraftRequest;
import com.influencer.koc.api.web.dto.SampleDeliveryResponse;
import com.influencer.koc.api.web.dto.SubmitDraftRequest;
import com.influencer.koc.core.application.port.in.ManageSampleDeliveryUseCase;
import com.influencer.koc.core.domain.model.SampleDeliveryStatus;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * A5 — Lô hàng mẫu (doc chiến dịch, bước 7-11):
 * Business gửi hàng -> KOC xác nhận nhận -> KOC nộp bản nháp ->
 * Business duyệt bản nháp -> KOC đăng bài -> scheduler chốt BREACHED.
 */
@RestController
@RequestMapping("/api/v1/sample-deliveries")
public class SampleDeliveryController {

    private final ManageSampleDeliveryUseCase useCase;

    public SampleDeliveryController(ManageSampleDeliveryUseCase useCase) {
        this.useCase = useCase;
    }

    /** Business gửi hàng mẫu cho KOC (campaignId từ chiến dịch của business). */
    @PostMapping
    @PreAuthorize("hasAnyRole('BUSINESS', 'ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public SampleDeliveryResponse create(@Valid @RequestBody CreateSampleDeliveryRequest request,
                                         @AuthenticationPrincipal Jwt jwt) {
        return SampleDeliveryResponse.from(useCase.create(TokenRoles.userId(jwt),
                new ManageSampleDeliveryUseCase.CreateCommand(
                        request.kocId(), request.campaignId(), request.productName(),
                        request.requiredPosts(), request.campaignDurationDays())));
    }

    /** KOC xác nhận đã nhận hàng — bắt đầu tính publishDeadline. */
    @PutMapping("/{id}/receive")
    @PreAuthorize("hasAnyRole('KOC', 'ADMIN')")
    public SampleDeliveryResponse receive(@PathVariable UUID id,
                                          @AuthenticationPrincipal Jwt jwt) {
        return SampleDeliveryResponse.from(
                useCase.receive(TokenRoles.userId(jwt), id));
    }

    /** Bước 9 — KOC nộp bản nháp (link). */
    @PostMapping("/{id}/draft")
    @PreAuthorize("hasAnyRole('KOC', 'ADMIN')")
    public SampleDeliveryResponse submitDraft(@PathVariable UUID id,
                                              @Valid @RequestBody SubmitDraftRequest request,
                                              @AuthenticationPrincipal Jwt jwt) {
        return SampleDeliveryResponse.from(
                useCase.submitDraft(TokenRoles.userId(jwt), id, request.draftUrl()));
    }

    /** Bước 10 — Business duyệt bản nháp: APPROVED / CHANGES_REQUESTED. */
    @PutMapping("/{id}/draft/review")
    @PreAuthorize("hasAnyRole('BUSINESS', 'ADMIN')")
    public SampleDeliveryResponse reviewDraft(@PathVariable UUID id,
                                              @Valid @RequestBody ReviewDraftRequest request,
                                              @AuthenticationPrincipal Jwt jwt) {
        boolean approved = "APPROVED".equals(request.decision());
        return SampleDeliveryResponse.from(
                useCase.reviewDraft(TokenRoles.userId(jwt), id, approved, request.notes()));
    }

    /** Bước 11 — KOC báo 1 bài đã đăng (chỉ sau bản nháp được duyệt). */
    @PostMapping("/{id}/report-post")
    @PreAuthorize("hasAnyRole('KOC', 'ADMIN')")
    public SampleDeliveryResponse reportPost(@PathVariable UUID id,
                                             @Valid @RequestBody ReportPostRequest request,
                                             @AuthenticationPrincipal Jwt jwt) {
        return SampleDeliveryResponse.from(
                useCase.reportPost(TokenRoles.userId(jwt), id, request.postUrl()));
    }

    /** KOC xem lô hàng của mình. */
    @GetMapping("/mine")
    @PreAuthorize("hasAnyRole('KOC', 'ADMIN')")
    public List<SampleDeliveryResponse> listMine(@AuthenticationPrincipal Jwt jwt) {
        return useCase.listMine(TokenRoles.userId(jwt)).stream()
                .map(SampleDeliveryResponse::from)
                .toList();
    }

    /** Business xem các lô mình đã gửi. */
    @GetMapping("/business")
    @PreAuthorize("hasAnyRole('BUSINESS', 'ADMIN')")
    public List<SampleDeliveryResponse> listByBusiness(@AuthenticationPrincipal Jwt jwt) {
        return useCase.listByBusiness(TokenRoles.userId(jwt)).stream()
                .map(SampleDeliveryResponse::from)
                .toList();
    }

    /** ADMIN — toàn bộ (lọc theo status — xem SampleDeliveryStatus). */
    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public List<SampleDeliveryResponse> listAll(
            @RequestParam(required = false) SampleDeliveryStatus status) {
        return useCase.listAll(status).stream()
                .map(SampleDeliveryResponse::from)
                .toList();
    }
}
