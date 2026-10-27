package com.influencer.koc.core.application.port.in;

import java.util.List;
import java.util.UUID;

/**
 * BIZ-5 — content-service hỏi koc-service: video TikTok của KOC còn tồn tại không
 * (dùng access token OAuth đã linked, không cần KOC login lại).
 *
 * <p>KOC chưa link / unlink TikTok → throw {@link
 * com.influencer.koc.core.domain.exception.TikTokVerificationException}
 * (caller content-service đánh FAIL, không skip).</p>
 */
public interface GetTikTokVideoQuery {

    /**
     * @param reason chỉ có khi available=false:
     *               NO_TIKTOK_ACCOUNT / NO_TOKEN / TOKEN_EXPIRED
     */
    record VideoInfo(UUID kocId, String videoId, boolean available, boolean exists,
                     String title, String description, List<String> hashtags, String reason) {
    }

    VideoInfo getVideo(UUID kocId, String videoId);
}
