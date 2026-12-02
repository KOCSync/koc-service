package com.influencer.koc.infra.social;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "social.oauth.youtube")
public record YouTubeOAuthProperties(String clientId, String clientSecret, String redirectUri) {
    @Override
    public String toString() {
        return "YouTubeOAuthProperties[credentials=redacted]";
    }
}
