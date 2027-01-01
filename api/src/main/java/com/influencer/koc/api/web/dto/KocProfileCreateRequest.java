package com.influencer.koc.api.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/** Tạo hồ sơ KOC — fullName bắt buộc (REQ_001 nếu thiếu). */
public record KocProfileCreateRequest(
        @NotBlank(message = "fullName không được để trống")
        @Size(max = 255, message = "fullName tối đa 255 ký tự") String fullName,
        String bio,
        @Size(max = 255, message = "category tối đa 255 ký tự") String category,
        @Size(max = 255, message = "location tối đa 255 ký tự") String location,
        @PositiveOrZero(message = "baseRate không được âm") BigDecimal baseRate,
        String demographics,
        @Size(max = 500, message = "avatarUrl tối đa 500 ký tự")
        @Pattern(regexp = "^(https?://.+)?$",
                message = "avatarUrl phải là URL http/https bắt đầu bằng https:// hoặc http://")
        String avatarUrl) {
}
