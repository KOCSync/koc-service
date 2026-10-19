package com.influencer.koc.scheduling;

import com.influencer.koc.core.application.port.in.ManageSampleDeliveryUseCase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * A5 — chốt BREACHED cho lô hàng mẫu quá publishDeadline mà chưa đủ bài.
 * Chạy mỗi 6 giờ (cron cấu hình qua app.sample-delivery.check-cron).
 */
@Component
public class SampleDeliveryScheduler {

    private static final Logger log = LoggerFactory.getLogger(SampleDeliveryScheduler.class);

    private final ManageSampleDeliveryUseCase useCase;

    public SampleDeliveryScheduler(ManageSampleDeliveryUseCase useCase) {
        this.useCase = useCase;
    }

    @Scheduled(cron = "${app.sample-delivery.check-cron:0 0 */6 * * *}")
    public void checkOverdue() {
        int breached = useCase.checkOverdue();
        if (breached > 0) {
            log.info("A5: {} lô hàng mẫu quá hạn chưa đăng đủ -> BREACHED", breached);
        }
    }
}
