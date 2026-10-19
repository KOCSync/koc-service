package com.influencer.koc.core.application.port.out;

import java.math.BigDecimal;

/** Gọi TikTok API — adapter ở infra (RestClient). Core chỉ khai báo port. */
public interface TikTokApiPort {

    /**
     * Xây URL redirect sang TikTok login (kèm state + PKCE code_challenge).
     *
     * @param state        CSRF token
     * @param codeChallenge PKCE S256 challenge (= BASE64URL(SHA256(codeVerifier)))
     */
    String buildAuthUrl(String state, String codeChallenge);

    /**
     * Đổi authorization code lấy access token — kèm PKCE code_verifier.
     * Trả cả refresh_token/expires_in (nếu TikTok trả về) để lưu phục vụ re-verify (A4).
     */
    TikTokToken exchangeCode(String code, String codeVerifier);

    /**
     * Đổi refresh_token lấy access token mới (grant_type=refresh_token) —
     * dùng khi re-verify mà access token đã hết hạn.
     */
    TikTokToken refreshAccessToken(String refreshToken);

    /**
     * Lấy thông tin user từ access token.
     * Trả về: display_name, follower_count, likes_count.
     */
    TikTokUserInfo fetchUserInfo(String accessToken);

    /**
     * Tính engagement rate từ user info.
     * Công thức: (likes_count / follower_count) × 100 (percent).
     * follower_count = 0 → engagementRate = 0.
     */
    /** Token trả về từ token endpoint — refreshToken/expiresInSeconds có thể null (TikTok tùy scope). */
    record TikTokToken(String accessToken, String refreshToken, Long expiresInSeconds) {
    }

    record TikTokUserInfo(String displayName, Integer followerCount, Long likesCount) {

        public BigDecimal engagementRate() {
            if (followerCount == null || followerCount == 0 || likesCount == null) {
                return BigDecimal.ZERO;
            }
            return BigDecimal.valueOf(likesCount)
                    .multiply(BigDecimal.valueOf(100))
                    .divide(BigDecimal.valueOf(followerCount), 2, java.math.RoundingMode.HALF_UP);
        }
    }
}
