package com.influencer.koc.core.application.service;

import com.influencer.koc.core.application.port.out.TikTokPostingPort.CreatorInfo;
import com.influencer.koc.core.application.port.out.TikTokPostingPort.PostSettings;
import com.influencer.koc.core.domain.exception.BadRequestException;

/** Validates the creator's explicit choices before a direct-post request is sent. */
public final class TikTokPostingPolicy {
    private TikTokPostingPolicy() { }

    public static void validate(CreatorInfo creator, PostSettings settings, boolean photo, Integer durationSeconds) {
        if (creator == null || settings == null) throw new BadRequestException("Thiếu thông tin đăng TikTok");
        if (!settings.consent()) throw new BadRequestException("Vui lòng đồng ý trước khi đăng lên TikTok");
        if (settings.privacy() == null || !creator.privacyOptions().contains(settings.privacy())) {
            throw new BadRequestException("Vui lòng chọn quyền riêng tư được TikTok hỗ trợ");
        }
        if (settings.allowComments() && creator.commentDisabled()) {
            throw new BadRequestException("Tài khoản TikTok đã tắt bình luận");
        }
        if (photo && (settings.allowDuet() || settings.allowStitch())) {
            throw new BadRequestException("Ảnh không hỗ trợ Duet hoặc Stitch");
        }
        if (!photo && ((settings.allowDuet() && creator.duetDisabled())
                || (settings.allowStitch() && creator.stitchDisabled()))) {
            throw new BadRequestException("Tài khoản TikTok đã tắt Duet hoặc Stitch");
        }
        if (!photo && (durationSeconds == null || durationSeconds <= 0
                || durationSeconds > creator.maxVideoDurationSeconds())) {
            throw new BadRequestException("Thời lượng video không phù hợp với tài khoản TikTok");
        }
        int limit = photo ? 4000 : 2200;
        if (settings.caption() != null && settings.caption().length() > limit) {
            throw new BadRequestException("Mô tả vượt quá giới hạn TikTok");
        }
        if (settings.commercialDisclosure() != (settings.ownBrand() || settings.brandedContent())) {
            throw new BadRequestException("Vui lòng chọn loại nội dung thương mại phù hợp");
        }
        if (settings.brandedContent() && !"PUBLIC_TO_EVERYONE".equals(settings.privacy())
                && !"MUTUAL_FOLLOW_FRIENDS".equals(settings.privacy())) {
            throw new BadRequestException("Nội dung hợp tác thương hiệu phải cho mọi người hoặc bạn bè xem");
        }
    }
}
