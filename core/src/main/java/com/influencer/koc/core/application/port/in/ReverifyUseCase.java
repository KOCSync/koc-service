package com.influencer.koc.core.application.port.in;

import com.influencer.koc.core.domain.model.SocialAccount;

import java.util.List;
import java.util.UUID;

/**
 * Re-verify định kỳ tài khoản MXH (fix A4 chống follow ảo):
 * dùng token OAuth đã lưu (mã hóa) để đọc lại số liệu thật từ TikTok —
 * access token hết hạn thì tự refresh.
 */
public interface ReverifyUseCase {

    /** Re-verify 1 tài khoản — trả về account đã cập nhật số liệu. Ném BadRequestException nếu thiếu token. */
    SocialAccount reverify(UUID socialAccountId);

    /**
     * Quét toàn bộ tài khoản OAuth đã lưu token — 1 lỗi không chặn các account còn lại.
     * Scheduler dùng để log kết quả.
     */
    ReverifyResult reverifyAll();

    /** Kết quả một lượt quét — scheduler log, không ném exception ra ngoài. */
    record ReverifyResult(int total, int updated, List<String> errors) {
    }
}
