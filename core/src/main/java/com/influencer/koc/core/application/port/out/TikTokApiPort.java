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
     * BIZ-5 — tra cứu 1 video của user qua v2/video/list (scope video.list):
     * exists=false nếu bài đã bị xóa / không thuộc danh sách — dùng cho
     * final-verify sau chiến dịch.
     * Trả về title + description + hashtags (cần request fields khi gọi API).
     */
    TikTokVideoInfo fetchVideoInfo(String accessToken, String videoId);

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

    record TikTokVideoInfo(String videoId, boolean exists, String title,
                           String description, java.util.List<String> hashtags) {
    }
}
