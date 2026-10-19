package com.influencer.koc.api.web.dto;

import com.influencer.koc.core.domain.model.PlatformType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * Tạo tài khoản MXH — chỉ khai handle, KHÔNG khai followers/engagement (fix A1).
 * Số liệu sẽ được điền qua luồng OAuth.
 */
public record SocialAccountCreateRequest(
        @NotNull(message = "platform không được để trống") PlatformType platform,
        @NotBlank(message = "handle không được để trống") String handle) {
}
