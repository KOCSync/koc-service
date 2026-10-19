package com.influencer.koc.api.web.dto;

/**
 * Sửa tài khoản MXH — patch semantics: null = giữ nguyên.
 * Chỉ sửa được handle; follower/engagement chỉ ghi qua OAuth (fix A1).
 */
public record SocialAccountUpdateRequest(
        String handle) {
}
