package com.influencer.koc.api.web.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

/** Business tạo lô hàng mẫu — campaignId lấy từ chiến dịch business đang chạy. */
public record CreateSampleDeliveryRequest(
        @NotNull UUID kocId,
        @NotNull UUID campaignId,
        @NotBlank String productName,
        @Min(1) Integer requiredPosts,
        @NotNull @Min(1) int campaignDurationDays) {
}
