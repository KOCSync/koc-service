package com.influencer.koc.core.application.port.out;

import com.influencer.koc.core.domain.model.SampleDelivery;
import com.influencer.koc.core.domain.model.SampleDeliveryStatus;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Lưu trữ SampleDelivery. */
public interface SampleDeliveryRepositoryPort {

    SampleDelivery save(SampleDelivery delivery);

    Optional<SampleDelivery> findById(UUID id);

    List<SampleDelivery> findByKocId(UUID kocId);

    List<SampleDelivery> findByBusinessId(UUID businessId);

    List<SampleDelivery> findAll();

    List<SampleDelivery> findByStatus(SampleDeliveryStatus status);

    /** IN_PROGRESS mà publishDeadline < now — scheduler chốt BREACHED. */
    List<SampleDelivery> findInProgressOverdue(LocalDateTime now);
}
