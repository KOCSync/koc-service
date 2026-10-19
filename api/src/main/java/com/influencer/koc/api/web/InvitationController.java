package com.influencer.koc.api.web;

import com.influencer.koc.api.security.TokenRoles;
import com.influencer.koc.api.web.dto.InvitationResponse;
import com.influencer.koc.api.web.dto.SendInvitationRequest;
import com.influencer.koc.core.application.port.in.GetInvitationQuery;
import com.influencer.koc.core.application.port.in.ManageInvitationUseCase;
import com.influencer.koc.core.application.port.in.RespondInvitationUseCase;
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
 * FR-06 (MOCK — invitation thật thuộc campaign-service):
 * Business gửi / theo dõi / huỷ lời mời; System tự hết hạn (scheduler).
 * KOC xem + phản hồi: confirm-knowledge → accept / reject.
 */
@RestController
@RequestMapping("/api/v1/invitations")
public class InvitationController {

    private final GetInvitationQuery getQuery;
    private final RespondInvitationUseCase respondUseCase;
    private final ManageInvitationUseCase manageUseCase;

    public InvitationController(GetInvitationQuery getQuery,
                                RespondInvitationUseCase respondUseCase,
                                ManageInvitationUseCase manageUseCase) {
        this.getQuery = getQuery;
        this.respondUseCase = respondUseCase;
        this.manageUseCase = manageUseCase;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('KOC', 'ADMIN')")
    public List<InvitationResponse> list(@RequestParam(defaultValue = "0") int page,
                                         @RequestParam(defaultValue = "20") int size,
                                         @AuthenticationPrincipal Jwt jwt) {
        return getQuery.list(TokenRoles.userId(jwt), page, size).stream()
                .map(InvitationResponse::from)
                .toList();
    }

    /** FR-06 — Business theo dõi các lời mời mình đã gửi. */
    @GetMapping("/business")
    @PreAuthorize("hasAnyRole('BUSINESS', 'ADMIN')")
    public List<InvitationResponse> listByBusiness(@RequestParam(defaultValue = "0") int page,
                                                   @RequestParam(defaultValue = "20") int size,
                                                   @AuthenticationPrincipal Jwt jwt) {
        return getQuery.listByBusiness(TokenRoles.userId(jwt), page, size).stream()
                .map(InvitationResponse::from)
                .toList();
    }

    /** FR-06 — Business gửi lời mời tới KOC. */
    @PostMapping
    @PreAuthorize("hasAnyRole('BUSINESS', 'ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public InvitationResponse send(@Valid @RequestBody SendInvitationRequest request,
                                   @AuthenticationPrincipal Jwt jwt) {
        return InvitationResponse.from(manageUseCase.send(TokenRoles.userId(jwt),
                new ManageInvitationUseCase.SendCommand(
                        request.campaignId(), request.kocId(),
                        request.campaignName(), request.businessName(),
                        request.productName(), request.productDescription(),
                        request.responseDeadline())));
    }

    /** FR-06 — Business huỷ lời mời (chỉ khi còn PENDING). */
    @PutMapping("/{id}/cancel")
    @PreAuthorize("hasAnyRole('BUSINESS', 'ADMIN')")
    public InvitationResponse cancel(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        return InvitationResponse.from(manageUseCase.cancel(TokenRoles.userId(jwt), id));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('KOC', 'ADMIN')")
    public InvitationResponse getById(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        return InvitationResponse.from(getQuery.getById(TokenRoles.userId(jwt), id));
    }

    /** Bước 1 — xác nhận đã đọc/hiểu kiến thức sản phẩm (bắt buộc trước accept). */
    @PutMapping("/{id}/confirm-knowledge")
    @PreAuthorize("hasAnyRole('KOC', 'ADMIN')")
    public InvitationResponse confirmKnowledge(@PathVariable UUID id,
                                               @AuthenticationPrincipal Jwt jwt) {
        return InvitationResponse.from(
                respondUseCase.confirmKnowledge(TokenRoles.userId(jwt), id));
    }

    /** Bước 2 — accept (403 nếu chưa confirm-knowledge). */
    @PutMapping("/{id}/accept")
    @PreAuthorize("hasAnyRole('KOC', 'ADMIN')")
    public InvitationResponse accept(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        return InvitationResponse.from(respondUseCase.accept(TokenRoles.userId(jwt), id));
    }

    @PutMapping("/{id}/reject")
    @PreAuthorize("hasAnyRole('KOC', 'ADMIN')")
    public InvitationResponse reject(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        return InvitationResponse.from(respondUseCase.reject(TokenRoles.userId(jwt), id));
    }
}
