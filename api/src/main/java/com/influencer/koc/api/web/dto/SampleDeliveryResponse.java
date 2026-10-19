package com.influencer.koc.api.web.dto;

import com.influencer.koc.core.domain.model.SampleDelivery;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/** Lô hàng mẫu + nghĩa vụ đăng bài (A5). */
public record SampleDeliveryResponse(
        UUID id,
        UUID kocId,
        UUID businessId,
        UUID campaignId,
        String productName,
        int requiredPosts,
        int campaignDurationDays,
        LocalDateTime sentAt,
        LocalDateTime receivedAt,
        LocalDateTime publishDeadline,
        int completedPosts,
        String status,
        List<String> postUrls) {

    public static SampleDeliveryResponse from(SampleDelivery d) {
        return new SampleDeliveryResponse(
                d.getId(), d.getKocId(), d.getBusinessId(), d.getCampaignId(),
                d.getProductName(), d.getRequiredPosts(), d.getCampaignDurationDays(),
                d.getSentAt(), d.getReceivedAt(), d.getPublishDeadline(),
                d.getCompletedPosts(), d.getStatus().name(), d.getPostUrls());
    }
}
