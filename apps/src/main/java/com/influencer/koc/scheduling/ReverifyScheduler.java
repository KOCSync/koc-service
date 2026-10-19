package com.influencer.koc.scheduling;

import com.influencer.koc.core.application.port.in.ReverifyUseCase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * A4 — re-verify định kỳ tài khoản MXH đã xác minh qua OAuth: đọc token MÃ HÓA
 * từ DB → refresh khi hết hạn → cập nhật follower/engagement thật (chống follow ảo).
 *
 * <p>Đặt ở apps layer vì core bắt buộc không phụ thuộc Spring.</p>
 */
@Component
public class ReverifyScheduler {

    private static final Logger log = LoggerFactory.getLogger(ReverifyScheduler.class);

    private final ReverifyUseCase reverifyUseCase;

    public ReverifyScheduler(ReverifyUseCase reverifyUseCase) {
        this.reverifyUseCase = reverifyUseCase;
    }

    /** Cron từ application.yml (mặc định 6h/lần). */
    @Scheduled(cron = "${app.oauth.reverify-cron:0 0 */6 * * *}")
    public void reverifySocialAccounts() {
        try {
            ReverifyUseCase.ReverifyResult result = reverifyUseCase.reverifyAll();
            if (result.total() > 0) {
                log.info("Re-verify OAuth: {}/{} tài khoản cập nhật, {} lỗi",
                        result.updated(), result.total(), result.errors().size());
                result.errors().forEach(e -> log.warn("Re-verify lỗi: {}", e));
            }
        } catch (Exception e) {
            log.error("Re-verify OAuth thất bại", e);
        }
    }
}
