package com.influencer.koc.api.web.dto;

import com.influencer.koc.core.domain.model.SocialAccount;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Tài khoản MXH trả về client. */
public record SocialAccountResponse(
        UUID id,
        UUID kocId,
        com.influencer.koc.core.domain.model.PlatformType platform,
        String handle,
        Integer followersCount,
        BigDecimal engagementRate,
        SocialAccount.Source source,
        Instant verifiedAt,
        Long followingCount,
        Long likesCount,
        Long videoCount,
        Instant statsFetchedAt,
        boolean needsReauth,
        Instant createdAt,
        Instant updatedAt,
        String displayName,
        String avatarUrl,
        String openId,
        boolean youtubeUploadAuthorized,
        boolean youtubeAnalyticsAuthorized) {

    public static SocialAccountResponse of(SocialAccount account) {
        return new SocialAccountResponse(
                account.getId(), account.getKocId(), account.getPlatform(), account.getHandle(),
                account.getFollowersCount(), account.getEngagementRate(), account.getSource(),
                account.getVerifiedAt(), account.getFollowingCount(), account.getLikesCount(),
                account.getVideoCount(), account.getStatsFetchedAt(), account.isNeedsReauth(), account.getCreatedAt(), account.getUpdatedAt(),
                account.getDisplayName(), account.getAvatarUrl(), account.getOpenId(),
                account.hasScope("https://www.googleapis.com/auth/youtube.upload"),
                account.hasScope("https://www.googleapis.com/auth/yt-analytics.readonly"));
    }
}
