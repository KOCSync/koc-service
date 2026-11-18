package com.influencer.koc.api.web;

import com.influencer.koc.api.security.TokenRoles;
import com.influencer.koc.core.application.port.in.GetKocProfileQuery;
import com.influencer.koc.core.application.port.in.SocialOAuthUseCase;
import com.influencer.koc.core.domain.exception.BadRequestException;
import com.influencer.koc.core.domain.model.SocialAccount;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.util.Map;
import java.util.UUID;

/**
 * Luồng OAuth TikTok — xác minh follower/engagement thật từ API (fix A1).
 *
 * <p>Flow:
 * 1. GET /{id}/authorize → 302 redirect sang TikTok login.
 * 2. TikTok redirect về /oauth/callback?code=xxx&state=yyy (public, không cần JWT).
 * 3. Callback trả JSON (Option A — chưa có frontend).</p>
 */
@RestController
@RequestMapping("/api/v1/social-accounts/oauth")
public class SocialOAuthController {

    private final SocialOAuthUseCase oauthUseCase;
    private final GetKocProfileQuery kocProfileQuery;

    public SocialOAuthController(SocialOAuthUseCase oauthUseCase,
                                 GetKocProfileQuery kocProfileQuery) {
        this.oauthUseCase = oauthUseCase;
        this.kocProfileQuery = kocProfileQuery;
    }

    /**
     * KOC bấm "Xác minh qua TikTok" → server redirect sang TikTok login.
     * Cần JWT (KOC tự xác minh tài khoản của mình).
     */
    @GetMapping("/{id}/authorize")
    @PreAuthorize("hasRole('KOC')")
    public void authorize(@PathVariable UUID id,
                          @AuthenticationPrincipal Jwt jwt,
                          jakarta.servlet.http.HttpServletResponse response) throws IOException {

        UUID kocId = kocProfileQuery.getMine(TokenRoles.userId(jwt)).getId();
        String authUrl = oauthUseCase.getAuthorizeUrl(kocId, id);
        response.sendRedirect(authUrl);
    }

    /**
     * Callback từ TikTok — PUBLIC (không JWT, browser redirect tới).
     * Trả JSON chứa kết quả (Option A — chưa có frontend).
     */
    @GetMapping("/callback")
    @ResponseStatus(HttpStatus.OK)
    public Map<String, Object> callback(@RequestParam(value = "code", required = false) String code,
                                        @RequestParam(value = "state", required = false) String state) {

        if (state == null || state.isBlank()) {
            throw new BadRequestException("Thiếu state");
        }
        try {
            SocialAccount account = oauthUseCase.handleCallback(code, state);
            String platformName = switch (account.getPlatform()) {
                case TIKTOK -> "TikTok";
                case FACEBOOK -> "Facebook";
                case YOUTUBE -> "YouTube";
                case INSTAGRAM -> "Instagram";
            };
            return Map.of(
                    "status", "success",
                    "message", "Xác minh " + platformName + " thành công",
                    "accountId", account.getId().toString(),
                    "followersCount", account.getFollowersCount() == null ? 0 : account.getFollowersCount(),
                    "engagementRate", account.getEngagementRate() == null ? 0 : account.getEngagementRate(),
                    "source", account.getSource().name(),
                    "verifiedAt", account.getVerifiedAt() == null ? "" : account.getVerifiedAt().toString());
        } catch (Exception e) {
            return Map.of(
                    "status", "error",
                    "message", e.getMessage() == null ? "Lỗi xử lý OAuth" : e.getMessage());
        }
    }
}
