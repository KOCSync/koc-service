package com.influencer.koc.infra.social;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class FacebookOAuthPropertiesTest {

    @Test
    void properties_readCorrectly() {
        FacebookOAuthProperties props = new FacebookOAuthProperties(
                "12345", "secret", "https://example.com/callback");
        assertThat(props.clientId()).isEqualTo("12345");
        assertThat(props.clientSecret()).isEqualTo("secret");
        assertThat(props.redirectUri()).isEqualTo("https://example.com/callback");
    }

    @Test
    void authUrlMethod_returnsBaseUrl() {
        FacebookOAuthProperties props = new FacebookOAuthProperties(
                "a", "b", "http://localhost/cb");
        assertThat(props.authUrl()).isEqualTo("https://www.facebook.com/v21.0/dialog/oauth");
    }

    @Test
    void buildAuthUrl_containsScopeWithPages() {
        FacebookOAuthProperties props = new FacebookOAuthProperties(
                "a", "b", "http://localhost/cb");
        FacebookGraphApiClient client = new FacebookGraphApiClient(props);
        String url = client.buildAuthUrl("test123", "ignored");
        assertThat(url)
                .contains("client_id=a")
                .contains("redirect_uri=http%3A%2F%2Flocalhost%2Fcb")
                .contains("scope=public_profile,email,pages_show_list,pages_read_engagement")
                .contains("state=test123");
    }
}