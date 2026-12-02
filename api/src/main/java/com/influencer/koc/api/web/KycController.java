package com.influencer.koc.api.web;

import com.influencer.koc.api.security.TokenRoles;
import com.influencer.koc.api.web.dto.KycStatusResponse;
import com.influencer.koc.core.application.port.in.GetKycQuery;
import com.influencer.koc.core.application.port.in.KycStatusView;
import com.influencer.koc.core.application.port.in.ManageKycSessionUseCase;
import com.influencer.koc.core.application.port.in.GetKocProfileQuery;
import com.influencer.koc.core.application.port.out.KycGatewayPort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

/**
 * KYC — facade của koc-service (domain verify nằm ở kyc-service, port 8088):
 * POST /kyc/verify (multipart: CCCD trước/sau + selfie) · GET /kyc.
 * Verify đồng bộ — response là kết quả đã chốt, không redirect/poll.
 */
@RestController
@RequestMapping("/api/v1/koc-profiles/kyc")
public class KycController {
    private final GetKocProfileQuery profiles;
    private final KycGatewayPort gateway;

    private final ManageKycSessionUseCase manageUseCase;
    private final GetKycQuery getQuery;

    public KycController(ManageKycSessionUseCase manageUseCase, GetKycQuery getQuery,
                          GetKocProfileQuery profiles, KycGatewayPort gateway) {
        this.manageUseCase = manageUseCase;
        this.getQuery = getQuery;
        this.profiles = profiles;
        this.gateway = gateway;
    }

    @PostMapping("/session")
    @PreAuthorize("hasRole('KOC')")
    public KycGatewayPort.HostedSession start(@AuthenticationPrincipal Jwt jwt) {
        return gateway.startSession(profiles.getMine(TokenRoles.userId(jwt)).getId());
    }

    @PostMapping("/verify")
    @PreAuthorize("hasAnyRole('KOC', 'ADMIN')")
    public KycStatusResponse verify(@AuthenticationPrincipal Jwt jwt,
                                    @RequestParam("front_image") MultipartFile frontImage,
                                    @RequestParam(value = "back_image", required = false)
                                    MultipartFile backImage,
                                    @RequestParam("selfie_image") MultipartFile selfieImage)
            throws IOException {
        KycStatusView view = manageUseCase.verify(TokenRoles.userId(jwt),
                frontImage.getBytes(),
                backImage == null ? null : backImage.getBytes(),
                selfieImage.getBytes());
        return toResponse(view);
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('KOC', 'ADMIN')")
    public KycStatusResponse getStatus(@AuthenticationPrincipal Jwt jwt) {
        return toResponse(getQuery.getStatus(TokenRoles.userId(jwt)));
    }

    private static KycStatusResponse toResponse(KycStatusView view) {
        return new KycStatusResponse(view.kycStatus(), view.status(), view.decisionSummary());
    }
}
