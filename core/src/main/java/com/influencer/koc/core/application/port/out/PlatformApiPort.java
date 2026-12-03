package com.influencer.koc.core.application.port.out;

import com.influencer.koc.core.domain.model.PlatformType;

import java.math.BigDecimal;
import java.util.List;

/**
 * Port chung cho MXH platform (TikTok / Facebook / Instagram) — adapter ở infra
 * (RestClient), core chỉ khai báo. Mỗi adapter khai {@link #platform()} để
 * registry Map&lt;PlatformType, PlatformApiPort&gt; dispatch đúng endpoint.
 *
 * <p>Các method không dùng (VD: Facebook không PKCE) nhận tham số nhưng bỏ qua.
 * Records dùng chung cho mọi platform.</p>
 */
public interface PlatformApiPort {

    PlatformType platform();

    String buildAuthUrl(String state, String codeChallenge);

    default String buildPostingAuthUrl(String state, String codeChallenge) {
        throw new UnsupportedOperationException("Platform does not support direct posting");
    }

    PlatformToken exchangeCode(String code, String codeVerifier);

    PlatformToken refreshAccessToken(String refreshToken);

    /**
     * Doi token ngan han sang token dai han (long-lived).
     * TikTok: khong can (exchangeCode da tra refresh_token, token da duoc refresh);
     * throw UnsupportedOperationException mac dinh.
     * Facebook: fb_exchange_token (short-lived -> ~60 ngay).
     */
    default PlatformToken exchangeForLongLivedToken(String accessToken) {
        throw new UnsupportedOperationException("Platform khong ho tro exchangeForLongLivedToken");
    }

    PlatformUserInfo fetchUserInfo(String accessToken);

    PlatformVideoInfo fetchVideoInfo(String accessToken, String videoId);

    default VideoPage listVideos(String accessToken, Long cursor, int maxCount) {
        throw new UnsupportedOperationException("Platform does not support video listing");
    }

    record VideoPage(List<VideoItem> videos, Long cursor, boolean hasMore) { }
    record VideoItem(String id, String title, Long createTime, Long duration, String embedLink,
                     Long likeCount, Long commentCount, Long shareCount, Long viewCount) { }

    /** Token trả về từ token endpoint — refreshToken/expiresInSeconds có thể null. */
    record PlatformToken(String accessToken, String refreshToken, Long expiresInSeconds, String openId, String scopes) {
        public PlatformToken(String accessToken, String refreshToken, Long expiresInSeconds, String openId) {
            this(accessToken, refreshToken, expiresInSeconds, openId, null);
        }
        public PlatformToken(String accessToken, String refreshToken, Long expiresInSeconds) {
            this(accessToken, refreshToken, expiresInSeconds, null, null);
        }
        @Override public String toString() { return "PlatformToken[credentials=redacted]"; }
    }

    /** followerCount/likesCount null khi platform không trả (Facebook User Token). */
    record PlatformUserInfo(String displayName, Integer followerCount, Long likesCount,
                            String openId, String unionId, String avatarUrl,
                            Long followingCount, Long videoCount) {
        public PlatformUserInfo(String displayName, Integer followerCount, Long likesCount,
                                String openId, String unionId, String avatarUrl) {
            this(displayName, followerCount, likesCount, openId, unionId, avatarUrl, null, null);
        }
        public PlatformUserInfo(String displayName, Integer followerCount, Long likesCount) {
            this(displayName, followerCount, likesCount, null, null, null, null, null);
        }

        public BigDecimal engagementRate() {
            if (followerCount == null || followerCount == 0 || likesCount == null) {
                return BigDecimal.ZERO;
            }
            return BigDecimal.valueOf(likesCount)
                    .multiply(BigDecimal.valueOf(100))
                    .divide(BigDecimal.valueOf(followerCount), 2, java.math.RoundingMode.HALF_UP);
        }
    }

    /**
     * Chống gian lận — 4 hiệu suất stat từ platform API
     * (view/like/comment/share) — nullable khi API trả thiếu/null.
     */
    record PlatformVideoInfo(String videoId, boolean exists, String title,
                             String description, java.util.List<String> hashtags,
                             Integer viewCount, Integer likeCount,
                             Integer commentCount, Integer shareCount) {
        public PlatformVideoInfo(String videoId, boolean exists, String title,
                                 String description, java.util.List<String> hashtags) {
            this(videoId, exists, title, description, hashtags, null, null, null, null);
        }
    }
}
