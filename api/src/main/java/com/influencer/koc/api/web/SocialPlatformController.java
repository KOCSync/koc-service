package com.influencer.koc.api.web;

import com.influencer.koc.api.security.TokenRoles;
import com.influencer.koc.api.web.dto.SocialPlatformResponse;
import com.influencer.koc.api.web.dto.SocialPlatformUpdateRequest;
import com.influencer.koc.core.application.port.in.ManageSocialPlatformUseCase;
import com.influencer.koc.core.domain.exception.BadRequestException;
import com.influencer.koc.core.domain.model.PlatformType;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/v1/social-platforms")
public class SocialPlatformController {
    private final ManageSocialPlatformUseCase useCase;
    public SocialPlatformController(ManageSocialPlatformUseCase useCase) { this.useCase=useCase; }
    @GetMapping public List<SocialPlatformResponse> list(){return useCase.list().stream().map(SocialPlatformResponse::from).toList();}
    @PatchMapping("/{code}") @PreAuthorize("hasRole('ADMIN')")
    public SocialPlatformResponse update(@PathVariable String code, @Valid @RequestBody SocialPlatformUpdateRequest request,
                                         @AuthenticationPrincipal Jwt jwt) {
        PlatformType type=parse(code);
        return SocialPlatformResponse.from(useCase.update(type,
                new ManageSocialPlatformUseCase.UpdateCommand(request.displayName(), request.enabled(),
                        request.verificationSupported()), TokenRoles.userId(jwt)));
    }
    private static PlatformType parse(String code){try{return PlatformType.valueOf(code.toUpperCase());}
        catch(Exception e){throw new BadRequestException("Platform không hợp lệ: "+code);}}
}
