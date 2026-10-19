package com.influencer.koc.api.web;

import com.influencer.koc.api.security.TokenRoles;
import com.influencer.koc.api.web.dto.CreateSampleDeliveryRequest;
import com.influencer.koc.api.web.dto.ReportPostRequest;
import com.influencer.koc.api.web.dto.SampleDeliveryResponse;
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
 * A5 — Lô hàng mẫu chống KOC nhận hàng không đăng:
 * Business tạo -> KOC xác nhận nhận -> báo bài -> scheduler chốt BREACHED.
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

    /** KOC báo 1 bài đã đăng — đủ số bài -> FULFILLED. */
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

    /** ADMIN — toàn bộ (lọc theo status: AWAITING_CONFIRMATION/IN_PROGRESS/FULFILLED/BREACHED). */
    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public List<SampleDeliveryResponse> listAll(
            @RequestParam(required = false) SampleDeliveryStatus status) {
        return useCase.listAll(status).stream()
                .map(SampleDeliveryResponse::from)
                .toList();
    }
}
