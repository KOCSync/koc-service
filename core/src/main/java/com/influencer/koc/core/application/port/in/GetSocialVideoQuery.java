package com.influencer.koc.core.application.port.in;

import com.influencer.koc.core.domain.model.PlatformType;

import java.util.List;
import java.util.UUID;

/**
 * BIZ-5 (multi-platform) — content-service hỏi koc-service: bài MXH của KOC
 * (TikTok/Facebook/Instagram) còn tồn tại không (dùng OAuth token đã linked).
 *
 * <p>KOC chưa link / unlink platform → throw {@link
 * com.influencer.koc.core.domain.exception.SocialVerificationException}
 * (caller content-service đánh FAIL, không skip).</p>
 */
public interface GetSocialVideoQuery {

    /**
     * @param platform platform của bài đăng — chọn OAuth account đúng loại
     * @param reason   chỉ có khi available=false:
     *                 NO_TIKTOK_ACCOUNT / NO_TOKEN / TOKEN_EXPIRED_NO_REFRESH...
     */
    record VideoInfo(UUID kocId, String platform, String videoId, boolean available, boolean exists,
                     String title, String description, List<String> hashtags, String reason) {
    }

    VideoInfo getVideo(UUID kocId, PlatformType platform, String videoId);
}
