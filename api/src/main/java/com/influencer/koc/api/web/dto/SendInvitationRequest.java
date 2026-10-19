package com.influencer.koc.api.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;
import java.util.UUID;

/**
 * FR-06 — Business gửi lời mời hợp tác (MOCK, invitation thật thuộc campaign-service).
 * productName/productDescription là "kiến thức sản phẩm" KOC phải xác nhận trước accept.
 */
public record SendInvitationRequest(
        @NotNull(message = "campaignId không được để trống") UUID campaignId,
        @NotNull(message = "kocId không được để trống") UUID kocId,
        String campaignName,
        String businessName,
        @NotBlank(message = "productName không được để trống") String productName,
        @NotBlank(message = "productDescription không được để trống") String productDescription,
        /** null = mặc định 7 ngày kể từ thời điểm gửi. */
        Instant responseDeadline) {
}
