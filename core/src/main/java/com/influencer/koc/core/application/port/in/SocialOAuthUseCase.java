package com.influencer.koc.core.application.port.in;

import com.influencer.koc.core.domain.model.SocialAccount;

import java.util.UUID;

/** Luồng OAuth xác minh tài khoản MXH — lấy số liệu thật từ API platform (fix A1). */
public interface SocialOAuthUseCase {

    /** Tạo state → trả URL để KOC redirect sang TikTok login. */
    String getAuthorizeUrl(UUID kocId, UUID socialAccountId);

    String getPostingAuthorizeUrl(UUID kocId, UUID socialAccountId);

    /**
     * Xử lý callback từ TikTok: exchange code → fetch user info → tính engagement → lưu.
     * Trả về account đã được cập nhật số liệu OAuth.
     */
    SocialAccount handleCallback(String code, String state);
}
