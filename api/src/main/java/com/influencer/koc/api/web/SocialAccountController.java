package com.influencer.koc.api.web;

import com.influencer.koc.api.security.TokenRoles;
import com.influencer.koc.api.web.dto.SocialAccountCreateRequest;
import com.influencer.koc.api.web.dto.SocialAccountResponse;
import com.influencer.koc.api.web.dto.SocialAccountUpdateRequest;
import com.influencer.koc.core.application.port.in.GetKocProfileQuery;
import com.influencer.koc.core.application.port.in.GetSocialAccountQuery;
import com.influencer.koc.core.application.port.in.ManageSocialAccountUseCase;
import com.influencer.koc.core.application.port.in.ReverifyUseCase;
import com.influencer.koc.core.domain.exception.BadRequestException;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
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

/** Tài khoản MXH của KOC — contract giữ nguyên của koc-service cũ. */
@RestController
@RequestMapping("/api/v1/social-accounts")
public class SocialAccountController {

    private final ManageSocialAccountUseCase manageUseCase;
    private final GetSocialAccountQuery getQuery;
    private final GetKocProfileQuery kocProfileQuery;
    private final ReverifyUseCase reverifyUseCase;
    private final com.influencer.koc.core.application.port.in.GetSocialVideoQuery videoQuery;

    public SocialAccountController(ManageSocialAccountUseCase manageUseCase,
                                   GetSocialAccountQuery getQuery,
                                   GetKocProfileQuery kocProfileQuery,
                                   ReverifyUseCase reverifyUseCase,
                                   com.influencer.koc.core.application.port.in.GetSocialVideoQuery videoQuery) {
        this.manageUseCase = manageUseCase;
        this.getQuery = getQuery;
        this.kocProfileQuery = kocProfileQuery;
        this.reverifyUseCase = reverifyUseCase;
        this.videoQuery = videoQuery;
    }

    /**
     * KOC tự tạo (lấy kocId từ hồ sơ của mình); ADMIN tạo hộ bắt buộc kèm {@code ?kocId=}.
     */
    @PostMapping
    @PreAuthorize("hasAnyRole('KOC', 'ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public SocialAccountResponse create(
            @Valid @RequestBody SocialAccountCreateRequest request,
            @RequestParam(required = false) UUID kocId,
            @AuthenticationPrincipal Jwt jwt) {

        UUID targetKocId;
        if (TokenRoles.isAdmin(jwt)) {
            if (kocId == null) {
                throw new BadRequestException("ADMIN phải chỉ định kocId khi tạo hộ");
            }
            targetKocId = kocId;
        } else {
            targetKocId = resolveMine(jwt);
        }

        return SocialAccountResponse.of(manageUseCase.create(targetKocId,
                new ManageSocialAccountUseCase.CreateCommand(
                        request.platform(), request.handle())));
    }

    @GetMapping("/mine")
    @PreAuthorize("hasAnyRole('KOC', 'ADMIN')")
    public List<SocialAccountResponse> getMine(@AuthenticationPrincipal Jwt jwt) {
        return getQuery.listByKocId(resolveMine(jwt)).stream()
                .map(SocialAccountResponse::of)
                .toList();
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('KOC', 'ADMIN')")
    public SocialAccountResponse update(@PathVariable UUID id,
                                        @Valid @RequestBody SocialAccountUpdateRequest request,
                                        @AuthenticationPrincipal Jwt jwt) {
        boolean isAdmin = TokenRoles.isAdmin(jwt);
        UUID kocId = isAdmin ? null : resolveMine(jwt);
        return SocialAccountResponse.of(manageUseCase.update(id, kocId,
                new ManageSocialAccountUseCase.UpdateCommand(request.handle()),
                isAdmin));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('KOC', 'ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        boolean isAdmin = TokenRoles.isAdmin(jwt);
        UUID kocId = isAdmin ? null : resolveMine(jwt);
        manageUseCase.delete(id, kocId, isAdmin);
    }

    @PatchMapping("/{id}/verify")
    @PreAuthorize("hasRole('ADMIN')")
    public SocialAccountResponse verify(@PathVariable UUID id) {
        return SocialAccountResponse.of(manageUseCase.verify(id));
    }

    /**
     * Re-verify ngay 1 tài khoản qua token OAuth đã lưu (fix A4) —
     * ADMIN trigger chủ động; scheduler tự chạy định kỳ.
     */
    @PostMapping("/{id}/reverify")
    @PreAuthorize("hasRole('ADMIN')")
    public SocialAccountResponse reverify(@PathVariable UUID id) {
        return SocialAccountResponse.of(reverifyUseCase.reverify(id));
    }

    @GetMapping("/{id}/tiktok/videos")
    @PreAuthorize("hasRole('KOC')")
    public com.influencer.koc.core.application.port.out.PlatformApiPort.VideoPage listTikTokVideos(
            @PathVariable UUID id, @RequestParam(required = false) Long cursor,
            @RequestParam(defaultValue = "20") int maxCount, @AuthenticationPrincipal Jwt jwt) {
        return videoQuery.listTikTokVideos(resolveMine(jwt), id, cursor, maxCount);
    }

    /** Hồ sơ KOC của caller — không có thì 404 "Chưa có hồ sơ KOC — tạo trước khi dùng". */
    private UUID resolveMine(Jwt jwt) {
        return kocProfileQuery.getMine(TokenRoles.userId(jwt)).getId();
    }
}
