package com.influencer.koc.api.web;

import com.influencer.koc.api.security.TokenRoles;
import com.influencer.koc.core.application.port.in.GetKocProfileQuery;
import com.influencer.koc.core.application.port.in.GetTikTokPostingInfo;
import com.influencer.koc.core.application.port.out.TikTokPostingPort.CreatorInfo;
import com.influencer.koc.core.application.port.out.TikTokPostingPort.PostingStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RequestParam;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/social-accounts/{accountId}/tiktok/posting")
public class TikTokPostingInfoController {
    private final GetTikTokPostingInfo query;
    private final GetKocProfileQuery profiles;

    public TikTokPostingInfoController(GetTikTokPostingInfo query, GetKocProfileQuery profiles) {
        this.query = query;
        this.profiles = profiles;
    }

    @GetMapping("/creator-info")
    @PreAuthorize("hasRole('KOC')")
    public CreatorInfo creatorInfo(@PathVariable UUID accountId, @AuthenticationPrincipal Jwt jwt) {
        return query.getCreatorInfo(profiles.getMine(TokenRoles.userId(jwt)).getId(), accountId);
    }

    @GetMapping("/status")
    @PreAuthorize("hasRole('KOC')")
    public PostingStatus status(@PathVariable UUID accountId, @RequestParam String publishId,
                                @AuthenticationPrincipal Jwt jwt) {
        return query.getStatus(profiles.getMine(TokenRoles.userId(jwt)).getId(), accountId, publishId);
    }
}
