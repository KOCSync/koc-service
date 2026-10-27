package com.influencer.koc.infra.social;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Cấu hình Facebook OAuth (Meta Graph API) — khai trong application.yml. */
@ConfigurationProperties(prefix = "social.oauth.facebook")
public record FacebookOAuthProperties(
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
