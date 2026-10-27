package com.influencer.koc.infra.social;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Cấu hình Instagram OAuth — Instagram có API chỉ với Business/Creator Account
 * được link vào Facebook Page, nên xác thực đi qua chính Facebook Login (Meta
 * App) với scope Instagram: social.oauth.instagram chỉ khác SCOPES Facebook.
 */
@ConfigurationProperties(prefix = "social.oauth.instagram")
public record InstagramOAuthProperties(
        String clientId,
        String clientSecret,
        String redirectUri) {

    public String graphVersion() {
        return "v21.0";
    }

    public String authUrl() {
        return "https://www.facebook.com/" + graphVersion() + "/dialog/oauth";
    }

    public String baseUrl() {
        return "https://graph.facebook.com/" + graphVersion();
    }
}
