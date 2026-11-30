package com.influencer.koc.infra.social;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class TikTokOAuthClientTest {
    @Test
    void exchangesCodeAndFetchesIdentity() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        TikTokOAuthClient client = new TikTokOAuthClient(
                new SocialOAuthProperties("key", "secret", "https://example.org/callback"), builder.build());
        server.expect(requestTo("https://open.tiktokapis.com/v2/oauth/token/"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_FORM_URLENCODED))
                .andExpect(content().string(org.hamcrest.Matchers.allOf(
                        org.hamcrest.Matchers.containsString("client_key=key"),
                        org.hamcrest.Matchers.containsString("client_secret=secret"),
                        org.hamcrest.Matchers.containsString("grant_type=authorization_code"),
                        org.hamcrest.Matchers.containsString("redirect_uri=https%3A%2F%2Fexample.org%2Fcallback"),
                        org.hamcrest.Matchers.containsString("code=the-code"))))
                .andRespond(withSuccess("{\"access_token\":\"access\",\"refresh_token\":\"refresh\",\"expires_in\":3600,\"open_id\":\"open\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://open.tiktokapis.com/v2/user/info/?fields=open_id,union_id,avatar_url,display_name,follower_count,likes_count"))
                .andExpect(header("Authorization", "Bearer access"))
                .andRespond(withSuccess("{\"data\":{\"user\":{\"open_id\":\"open\",\"union_id\":\"union\",\"avatar_url\":\"https://example.org/avatar\",\"display_name\":\"Creator\"}},\"error\":{\"code\":\"ok\"}}", MediaType.APPLICATION_JSON));
        var token = client.exchangeCode("the-code", "verifier");
        var user = client.fetchUserInfo(token.accessToken());
        assertThat(token.openId()).isEqualTo("open");
        assertThat(token.refreshToken()).isEqualTo("refresh");
        assertThat(token.expiresInSeconds()).isEqualTo(3600);
        assertThat(user.openId()).isEqualTo("open");
        assertThat(user.unionId()).isEqualTo("union");
        assertThat(user.avatarUrl()).isEqualTo("https://example.org/avatar");
        assertThat(user.displayName()).isEqualTo("Creator");
        server.verify();
    }

    @Test
    void tokenErrorsDoNotExposeResponseBody() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        TikTokOAuthClient client = new TikTokOAuthClient(
                new SocialOAuthProperties("key", "secret", "https://example.org/callback"), builder.build());
        server.expect(requestTo("https://open.tiktokapis.com/v2/oauth/token/"))
                .andRespond(withBadRequest().body("secret-token").contentType(MediaType.APPLICATION_JSON));
        assertThatThrownBy(() -> client.exchangeCode("code", "verifier"))
                .hasMessageNotContaining("secret-token");
        server.verify();
    }
}
