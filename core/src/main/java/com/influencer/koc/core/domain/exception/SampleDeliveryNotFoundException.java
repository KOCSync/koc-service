package com.influencer.koc.core.domain.exception;

/** Không tìm thấy SampleDelivery (hoặc không thuộc người gọi) — HTTP 404. */
public class SampleDeliveryNotFoundException extends DomainException {

    public SampleDeliveryNotFoundException(String message) {
        super(message);
    }
}
