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
    void asksForPostingPermissionOnlyForExplicitPostingAuthorization() {
        TikTokOAuthClient client = new TikTokOAuthClient(
                new SocialOAuthProperties("key", "secret", "https://example.org/callback"));
        assertThat(client.buildAuthUrl("state", "challenge")).doesNotContain("video.publish");
        assertThat(client.buildPostingAuthUrl("state", "challenge"))
                .contains("scope=user.info.basic,user.info.stats,video.list,video.publish");
    }

    @Test
    void queriesOwnedVideoAndReadsMetricsFromSuccessfulV2Response() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        TikTokOAuthClient client = new TikTokOAuthClient(
                new SocialOAuthProperties("key", "secret", "https://example.org/callback"), builder.build());
        server.expect(requestTo("https://open.tiktokapis.com/v2/video/query/?fields=id,title,video_description,view_count,like_count,comment_count,share_count"))
                .andExpect(header("Authorization", "Bearer access"))
                .andExpect(content().json("{\"filters\":{\"video_ids\":[\"7713855924397657364\"]}}"))
                .andRespond(withSuccess("{\"data\":{\"videos\":[{\"id\":\"7713855924397657364\",\"title\":\"Demo\",\"video_description\":\"Hello #demo\",\"view_count\":123,\"like_count\":7,\"comment_count\":2,\"share_count\":1}]},\"error\":{\"code\":\"ok\"}}", MediaType.APPLICATION_JSON));
        var video = client.fetchVideoInfo("access", "7713855924397657364");
        assertThat(video.exists()).isTrue();
        assertThat(video.viewCount()).isEqualTo(123);
        assertThat(video.likeCount()).isEqualTo(7);
        assertThat(video.commentCount()).isEqualTo(2);
        assertThat(video.shareCount()).isEqualTo(1);
        assertThat(video.hashtags()).contains("demo");
        server.verify();
    }

    @Test
    void refusesToWrapViewsBeyondSupportedRange() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        TikTokOAuthClient client = new TikTokOAuthClient(
                new SocialOAuthProperties("key", "secret", "https://example.org/callback"), builder.build());
        server.expect(requestTo(org.hamcrest.Matchers.containsString("/v2/video/query/")))
                .andRespond(withSuccess("{\"data\":{\"videos\":[{\"id\":\"1\",\"view_count\":2147483648}]},\"error\":{\"code\":\"ok\"}}", MediaType.APPLICATION_JSON));
        assertThatThrownBy(() -> client.fetchVideoInfo("access", "1"))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("supported range");
    }

    @Test
    void emptyVideoResultIsNotMistakenForApiFailure() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        TikTokOAuthClient client = new TikTokOAuthClient(
                new SocialOAuthProperties("key", "secret", "https://example.org/callback"), builder.build());
        server.expect(requestTo(org.hamcrest.Matchers.containsString("/v2/video/query/")))
                .andRespond(withSuccess("{\"data\":{\"videos\":[]},\"error\":{\"code\":\"ok\"}}", MediaType.APPLICATION_JSON));
        assertThat(client.fetchVideoInfo("access", "1").exists()).isFalse();
    }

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
        server.expect(requestTo("https://open.tiktokapis.com/v2/user/info/?fields=open_id,union_id,avatar_url,display_name,follower_count,following_count,likes_count,video_count"))
                .andExpect(header("Authorization", "Bearer access"))
                .andRespond(withSuccess("{\"data\":{\"user\":{\"open_id\":\"open\",\"union_id\":\"union\",\"avatar_url\":\"https://example.org/avatar\",\"display_name\":\"Creator\",\"follower_count\":42,\"following_count\":10,\"likes_count\":99,\"video_count\":3}},\"error\":{\"code\":\"ok\"}}", MediaType.APPLICATION_JSON));
        var token = client.exchangeCode("the-code", "verifier");
        var user = client.fetchUserInfo(token.accessToken());
        assertThat(token.openId()).isEqualTo("open");
        assertThat(token.refreshToken()).isEqualTo("refresh");
        assertThat(token.expiresInSeconds()).isEqualTo(3600);
        assertThat(user.openId()).isEqualTo("open");
        assertThat(user.unionId()).isEqualTo("union");
        assertThat(user.avatarUrl()).isEqualTo("https://example.org/avatar");
        assertThat(user.displayName()).isEqualTo("Creator");
        assertThat(user.followingCount()).isEqualTo(10);
        assertThat(user.likesCount()).isEqualTo(99);
        assertThat(user.videoCount()).isEqualTo(3);
        server.verify();
    }

    @Test
    void scopeErrorsRequireReauthorizationWithoutLeakingProviderResponse() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        TikTokOAuthClient client = new TikTokOAuthClient(
                new SocialOAuthProperties("key", "secret", "https://example.org/callback"), builder.build());
        server.expect(requestTo(org.hamcrest.Matchers.containsString("/v2/user/info/")))
                .andRespond(withStatus(org.springframework.http.HttpStatus.UNAUTHORIZED)
                        .body("{\"error\":{\"code\":\"scope_not_authorized\",\"message\":\"private\"}}")
                        .contentType(MediaType.APPLICATION_JSON));
        assertThatThrownBy(() -> client.fetchUserInfo("access"))
                .isInstanceOf(com.influencer.koc.core.domain.exception.SocialScopeException.class)
                .hasMessageNotContaining("private");
        server.verify();
    }

    @Test
    void incompleteStatisticsAreRejectedRatherThanStoredAsEmptyValues() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        TikTokOAuthClient client = new TikTokOAuthClient(
                new SocialOAuthProperties("key", "secret", "https://example.org/callback"), builder.build());
        server.expect(requestTo(org.hamcrest.Matchers.containsString("/v2/user/info/")))
                .andRespond(withSuccess("{\"data\":{\"user\":{\"open_id\":\"open\",\"follower_count\":42}},\"error\":{\"code\":\"ok\"}}", MediaType.APPLICATION_JSON));
        assertThatThrownBy(() -> client.fetchUserInfo("access"))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("statistics");
        server.verify();
    }

    @Test
    void listsVideosWithCursorAndBearerToken() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        TikTokOAuthClient client = new TikTokOAuthClient(
                new SocialOAuthProperties("key", "secret", "https://example.org/callback"), builder.build());
        server.expect(requestTo(org.hamcrest.Matchers.containsString("/v2/video/list/?fields=")))
                .andExpect(header("Authorization", "Bearer access"))
                .andExpect(content().json("{\"max_count\":20,\"cursor\":123}"))
                .andRespond(withSuccess("{\"data\":{\"videos\":[{\"id\":\"12345678901234567890\",\"title\":\"Example\",\"create_time\":1700000000,\"duration\":15,\"embed_link\":\"https://example.org/embed\",\"like_count\":9,\"comment_count\":2,\"share_count\":3,\"view_count\":20}],\"cursor\":456,\"has_more\":true},\"error\":{\"code\":\"ok\"}}", MediaType.APPLICATION_JSON));
        var result = client.listVideos("access", 123L, 20);
        assertThat(result.hasMore()).isTrue();
        assertThat(result.cursor()).isEqualTo(456);
        assertThat(result.videos()).singleElement().satisfies(video -> {
            assertThat(video.id()).isEqualTo("12345678901234567890");
            assertThat(video.viewCount()).isEqualTo(20);
        });
        server.verify();
    }

    @Test
    void expiredRefreshTokenRequestsReauthorization() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        TikTokOAuthClient client = new TikTokOAuthClient(
                new SocialOAuthProperties("key", "secret", "https://example.org/callback"), builder.build());
        server.expect(requestTo("https://open.tiktokapis.com/v2/oauth/token/"))
                .andRespond(withBadRequest().body("{\"error\":\"invalid_grant\",\"error_description\":\"secret-token\"}")
                        .contentType(MediaType.APPLICATION_JSON));
        assertThatThrownBy(() -> client.refreshAccessToken("old-token"))
                .isInstanceOf(com.influencer.koc.core.domain.exception.SocialReauthorizationException.class)
                .hasMessageContaining("xác thực lại").hasMessageNotContaining("secret-token");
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
