package com.influencer.koc.infra.social;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Cấu hình TikTok OAuth — khai trong application.yml. */
@ConfigurationProperties(prefix = "social.oauth.tiktok")
public record SocialOAuthProperties(
        String clientKey,
        String clientSecret,
        String redirectUri) {

    public String authUrl() {
        return "https://www.tiktok.com/v2/auth/authorize/";
    }

    public String tokenUrl() {
        return "https://open.tiktokapis.com/v2/oauth/token/";
    }

    public String userInfoUrl() {
        return "https://open.tiktokapis.com/v2/user/info/";
    }
}
