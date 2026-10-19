package com.influencer.koc.core.application.port.out;

import java.util.UUID;

/** Lưu state tạm cho OAuth flow — chống CSRF/replay + PKCE code_verifier. Adapter ở infra (in-memory). */
public interface OAuthStateStorePort {

    /** Lưu state (TTL ~10 phút) kèm code_verifier của PKCE. */
    void save(String state, UUID kocId, UUID socialAccountId, String codeVerifier);

    /**
     * Validate + xóa state (one-time use).
     * Trả về record chứa kocId + socialAccountId + codeVerifier nếu hợp lệ,
     * null nếu không tìm thấy hoặc hết hạn.
     */
    OAuthState consume(String state);

    record OAuthState(UUID kocId, UUID socialAccountId, String codeVerifier) {
    }
}
