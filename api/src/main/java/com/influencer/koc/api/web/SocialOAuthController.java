package com.influencer.koc.api.web;

import com.influencer.koc.api.security.TokenRoles;
import com.influencer.koc.core.application.port.in.GetKocProfileQuery;
import com.influencer.koc.core.application.port.in.SocialOAuthUseCase;
import com.influencer.koc.core.domain.exception.BadRequestException;
import com.influencer.koc.core.domain.exception.OperationNotPermittedException;
import com.influencer.koc.core.domain.exception.SocialScopeException;
import com.influencer.koc.core.domain.exception.YouTubeAuthorizationException;
import com.influencer.koc.core.domain.model.SocialAccount;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/social-accounts/oauth")
public class SocialOAuthController {
    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(SocialOAuthController.class);

    private final SocialOAuthUseCase oauthUseCase;
    private final GetKocProfileQuery kocProfileQuery;
    private final String frontendUrl;

    public SocialOAuthController(SocialOAuthUseCase oauthUseCase,
                                 GetKocProfileQuery kocProfileQuery,
                                 @Value("${app.oauth.frontend-url:http://localhost:5173}") String frontendUrl) {
        this.oauthUseCase = oauthUseCase;
        this.kocProfileQuery = kocProfileQuery;
        this.frontendUrl = frontendUrl;
    }

    @GetMapping("/{id}/authorize-url")
    @PreAuthorize("hasRole('KOC')")
    public Map<String, String> authorizeUrl(@PathVariable UUID id,
                                             @AuthenticationPrincipal Jwt jwt) {

        UUID kocId = kocProfileQuery.getMine(TokenRoles.userId(jwt)).getId();
        String authUrl = oauthUseCase.getAuthorizeUrl(kocId, id);
        return Map.of("url", authUrl);
    }

    @GetMapping("/{id}/posting-authorize-url")
    @PreAuthorize("hasRole('KOC')")
    public Map<String, String> postingAuthorizeUrl(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        UUID kocId = kocProfileQuery.getMine(TokenRoles.userId(jwt)).getId();
        return Map.of("url", oauthUseCase.getPostingAuthorizeUrl(kocId, id));
    }

    @GetMapping("/callback")
    public ResponseEntity<Void> callback(@RequestParam(value = "code", required = false) String code,
                                         @RequestParam(value = "state", required = false) String state) {

        try {
            if (state == null || state.isBlank()) {
                throw new BadRequestException("Thiếu state");
            }
            SocialAccount account = oauthUseCase.handleCallback(code, state);
            String platformName = switch (account.getPlatform()) {
                case TIKTOK -> "TikTok";
                case FACEBOOK -> "Facebook";
                case YOUTUBE -> "YouTube";
                case INSTAGRAM -> "Instagram";
            };
            String redirect = frontendUrl + "/koc/onboarding"
                    + "?oauth_status=success"
                    + "&platform=" + platformName
                    + "&followers=" + (account.getFollowersCount() == null ? 0 : account.getFollowersCount())
                    + "&engagement=" + (account.getEngagementRate() == null ? 0 : account.getEngagementRate());
            return ResponseEntity.status(HttpStatus.FOUND)
                    .location(URI.create(redirect))
                    .build();
        } catch (YouTubeAuthorizationException e) {
            log.warn("YouTube authorization rejected code={}", e.code());
            return oauthError(e.code(), e.publicMessage());
        } catch (com.influencer.koc.core.application.port.out.YouTubePublishingPort.Failure e) {
            log.warn("YouTube authorization rejected code={}", e.code());
            return oauthError(e.code(), e.code().startsWith("QUOTA_") ? "Đã hết lượt API YouTube hôm nay. Vui lòng thử lại sau khi hạn mức đặt lại."
                    : "Chưa thể cấp quyền YouTube. Vui lòng thử lại.");
        } catch (SocialScopeException | OperationNotPermittedException e) {
            String redirect = frontendUrl + "/koc/onboarding?oauth_status=error&message="
                    + java.net.URLEncoder.encode(e.getMessage(), java.nio.charset.StandardCharsets.UTF_8);
            return ResponseEntity.status(HttpStatus.FOUND).location(URI.create(redirect)).build();
        } catch (Exception e) {
            // Do not log the exception/stack: HTTP exceptions can contain tokens or callback URLs.
            Throwable cause=e; String sqlState=null;
            for(int depth=0;depth<8 && cause!=null;depth++,cause=cause.getCause()) {
                if(cause instanceof java.sql.SQLException sql) sqlState=sql.getSQLState();
            }
            log.warn("Social authorization failed type={} sqlState={}",e.getClass().getSimpleName(),sqlState);
            if("23505".equals(sqlState)) return oauthError("OAUTH_DUPLICATE_ACCOUNT", "Kênh hoặc tài khoản này đã được liên kết. Vui lòng kiểm tra tài khoản KOC đang sở hữu kênh.");
            String redirect = frontendUrl + "/koc/onboarding"
                    + "?oauth_status=error"
                    + "&message=Khong%20the%20xac%20minh%20tai%20khoan.%20Vui%20long%20thu%20lai.";
            return ResponseEntity.status(HttpStatus.FOUND)
                    .location(URI.create(redirect))
                    .build();
        }
    }

    private ResponseEntity<Void> oauthError(String code,String message) {
        String redirect=frontendUrl+"/koc/onboarding?oauth_status=error&error_code="+code+"&message="
                +java.net.URLEncoder.encode(message,java.nio.charset.StandardCharsets.UTF_8);
        return ResponseEntity.status(HttpStatus.FOUND).location(URI.create(redirect)).build();
    }
}
