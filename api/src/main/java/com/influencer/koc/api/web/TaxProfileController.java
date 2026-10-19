package com.influencer.koc.api.web;

import com.influencer.koc.api.security.TokenRoles;
import com.influencer.koc.api.web.dto.TaxProfileRequest;
import com.influencer.koc.api.web.dto.TaxProfileResponse;
import com.influencer.koc.core.application.port.in.GetKocProfileQuery;
import com.influencer.koc.core.application.port.in.ManageTaxProfileUseCase;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Hồ sơ thuế của KOC — contract giữ nguyên của koc-service cũ. */
@RestController
@RequestMapping("/api/v1/tax-profiles")
public class TaxProfileController {

    private final ManageTaxProfileUseCase manageUseCase;
    private final GetKocProfileQuery kocProfileQuery;

    public TaxProfileController(ManageTaxProfileUseCase manageUseCase,
                                GetKocProfileQuery kocProfileQuery) {
        this.manageUseCase = manageUseCase;
        this.kocProfileQuery = kocProfileQuery;
    }

    @PutMapping("/mine")
    @PreAuthorize("hasAnyRole('KOC', 'ADMIN')")
    public TaxProfileResponse upsertMine(@Valid @RequestBody TaxProfileRequest request,
                                         @AuthenticationPrincipal Jwt jwt) {
        UUID kocId = kocProfileQuery.getMine(TokenRoles.userId(jwt)).getId();
        return TaxProfileResponse.of(manageUseCase.upsertMine(kocId,
                new ManageTaxProfileUseCase.UpsertCommand(
                        request.taxCode(), request.idNumber(), request.taxResident())));
    }

    @GetMapping("/mine")
    @PreAuthorize("hasAnyRole('KOC', 'ADMIN')")
    public TaxProfileResponse getMine(@AuthenticationPrincipal Jwt jwt) {
        UUID kocId = kocProfileQuery.getMine(TokenRoles.userId(jwt)).getId();
        return TaxProfileResponse.of(manageUseCase.getByKocId(kocId));
    }

    @GetMapping("/koc/{kocId}")
    @PreAuthorize("hasRole('ADMIN')")
    public TaxProfileResponse getByKocId(@PathVariable UUID kocId) {
        return TaxProfileResponse.of(manageUseCase.getByKocId(kocId));
    }
}
