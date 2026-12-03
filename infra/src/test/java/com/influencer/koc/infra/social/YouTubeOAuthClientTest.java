package com.influencer.koc.infra.social;

import com.influencer.koc.core.domain.exception.SocialReauthorizationException;
import com.influencer.koc.core.domain.exception.SocialScopeException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class YouTubeOAuthClientTest {
    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final YouTubeOAuthProperties config = new YouTubeOAuthProperties("client", "secret-marker", "https://example.org/callback");
    private final YouTubeOAuthClient client = new YouTubeOAuthClient(config, builder.build());
    private static final String CHANNEL = "https://www.googleapis.com/youtube/v3/channels?part=snippet,statistics&mine=true";
    private static final String PROFILE = """
            {"items":[{"id":"UCchannel","snippet":{"title":"Creator","thumbnails":{"default":{"url":"https://example.org/avatar"}}},
            "statistics":{"subscriberCount":"123","videoCount":"4","hiddenSubscriberCount":false}}]}
            """;

    @Test void requestsReadonlyOfflineConsentWithPkceAndState() {
        assertThat(client.buildAuthUrl("state", "challenge"))
                .startsWith("https://accounts.google.com/o/oauth2/v2/auth?")
                .contains("state=state", "access_type=offline", "prompt=consent", "code_challenge=challenge", "code_challenge_method=S256", "youtube.readonly")
                .doesNotContain("secret-marker", "youtube.upload");
        assertThat(config.toString()).doesNotContain("secret-marker");
    }

    @Test void requestsUploadAndAnalyticsOnlyForExplicitPostingConsent() {
        var url=client.buildPostingAuthUrl("state","challenge");
        assertThat(url).contains("youtube.upload","yt-analytics.readonly","youtube.readonly","include_granted_scopes=true");
        assertThat(client.buildAuthUrl("state","challenge")).doesNotContain("youtube.upload","yt-analytics.readonly");
    }

    @Test void preservesTheActualGrantedScopesFromGoogleTokenResponse() {
        server.expect(requestTo("https://oauth2.googleapis.com/token"))
                .andRespond(withSuccess("{\"access_token\":\"access\",\"expires_in\":3600,\"scope\":\"https://www.googleapis.com/auth/youtube.readonly\"}",MediaType.APPLICATION_JSON));
        assertThat(client.exchangeCode("code","verifier").scopes()).isEqualTo("https://www.googleapis.com/auth/youtube.readonly");
    }

    @Test void exchangesFormEncodedCodeWithSameCallbackAndVerifier() {
        server.expect(requestTo("https://oauth2.googleapis.com/token"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_FORM_URLENCODED))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("grant_type=authorization_code")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("client_secret=secret-marker")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("redirect_uri=https%3A%2F%2Fexample.org%2Fcallback")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("code_verifier=verifier")))
                .andRespond(withSuccess("{\"access_token\":\"access\",\"refresh_token\":\"refresh\",\"expires_in\":3600}", MediaType.APPLICATION_JSON));
        var result = client.exchangeCode("code", "verifier");
        assertThat(result.accessToken()).isEqualTo("access");
        assertThat(result.refreshToken()).isEqualTo("refresh");
        assertThat(result.expiresInSeconds()).isEqualTo(3600);
        server.verify();
    }

    @Test void readsOwnedChannelIdentityAndRealStatistics() {
        server.expect(requestTo(CHANNEL)).andExpect(header("Authorization", "Bearer access"))
                .andRespond(withSuccess(PROFILE, MediaType.APPLICATION_JSON));
        var result = client.fetchUserInfo("access");
        assertThat(result.openId()).isEqualTo("UCchannel");
        assertThat(result.displayName()).isEqualTo("Creator");
        assertThat(result.followerCount()).isEqualTo(123);
        assertThat(result.videoCount()).isEqualTo(4);
        assertThat(result.likesCount()).isNull();
        server.verify();
    }

    @Test void preservesHiddenSubscribersAsUnknown() {
        server.expect(requestTo(CHANNEL)).andRespond(withSuccess(PROFILE.replace("\"subscriberCount\":\"123\",", "").replace("false", "true"), MediaType.APPLICATION_JSON));
        assertThat(client.fetchUserInfo("access").followerCount()).isNull();
    }

    @Test void rejectsMissingOrAmbiguousChannelsAndMissingStatistics() {
        for (String response : new String[]{"{\"items\":[]}", "{\"items\":[{},{}]}", PROFILE.replace("\"subscriberCount\":\"123\",", "")}) {
            server.reset();
            server.expect(requestTo(CHANNEL)).andRespond(withSuccess(response, MediaType.APPLICATION_JSON));
            assertThatThrownBy(() -> client.fetchUserInfo("access")).isInstanceOf(IllegalStateException.class);
            server.verify();
        }
    }

    @Test void refreshRetainsAbsentRefreshTokenForDomainToPreserveOldOne() {
        server.expect(requestTo("https://oauth2.googleapis.com/token"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("grant_type=refresh_token")))
                .andRespond(withSuccess("{\"access_token\":\"new\",\"expires_in\":3600}", MediaType.APPLICATION_JSON));
        assertThat(client.refreshAccessToken("old-refresh").refreshToken()).isNull();
    }

    @Test void invalidGrantRequiresReauthorizationWithoutExposingProviderBody() {
        server.expect(requestTo("https://oauth2.googleapis.com/token"))
                .andRespond(withStatus(HttpStatus.BAD_REQUEST).contentType(MediaType.APPLICATION_JSON)
                        .body("{\"error\":\"invalid_grant\",\"error_description\":\"secret-marker access refresh\"}"));
        assertThatThrownBy(() -> client.refreshAccessToken("old-refresh"))
                .isInstanceOf(SocialReauthorizationException.class).hasMessageContaining("YouTube")
                .hasMessageNotContaining("secret-marker").hasNoCause();
    }

    @Test void insufficientScopeIsDistinguishedFromQuotaFailure() {
        server.expect(requestTo(CHANNEL)).andRespond(withStatus(HttpStatus.FORBIDDEN).contentType(MediaType.APPLICATION_JSON)
                .body("{\"error\":{\"details\":[{\"reason\":\"ACCESS_TOKEN_SCOPE_INSUFFICIENT\"}]}}"));
        assertThatThrownBy(() -> client.fetchUserInfo("access")).isInstanceOf(SocialScopeException.class);
        server.reset();
        server.expect(requestTo(CHANNEL)).andRespond(withStatus(HttpStatus.FORBIDDEN).contentType(MediaType.APPLICATION_JSON)
                .body("{\"error\":{\"errors\":[{\"reason\":\"quotaExceeded\"}]}}"));
        assertThatThrownBy(() -> client.fetchUserInfo("access")).isInstanceOf(IllegalStateException.class)
                .hasMessageNotContaining("quotaExceeded").hasNoCause();
    }

    @Test void rejectsVideoOwnedByAnotherChannel() {
        server.expect(requestTo(CHANNEL)).andRespond(withSuccess(PROFILE, MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://www.googleapis.com/youtube/v3/videos?part=snippet,statistics&id=abcdefghijk"))
                .andRespond(withSuccess("{\"items\":[{\"snippet\":{\"channelId\":\"other\"}}]}", MediaType.APPLICATION_JSON));
        assertThat(client.fetchVideoInfo("access", "abcdefghijk").exists()).isFalse();
        server.verify();
    }

    @Test void missingConfigurationFailsWithoutProviderRequest() {
        var missing = new YouTubeOAuthClient(new YouTubeOAuthProperties("", "", ""), builder.build());
        assertThatThrownBy(() -> missing.buildAuthUrl("state", "challenge")).hasMessage("YouTube OAuth is not configured");
        server.verify();
    }

    @Test void readsOwnedVideoMetricsWithoutInventingShares() {
        server.expect(requestTo(CHANNEL)).andRespond(withSuccess(PROFILE, MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://www.googleapis.com/youtube/v3/videos?part=snippet,statistics&id=abcdefghijk"))
                .andRespond(withSuccess("""
                        {"items":[{"snippet":{"channelId":"UCchannel","title":"Video","description":"Demo"},
                        "statistics":{"viewCount":"999","likeCount":"7","commentCount":"2"}}]}
                        """, MediaType.APPLICATION_JSON));
        var result = client.fetchVideoInfo("access", "abcdefghijk");
        assertThat(result.exists()).isTrue();
        assertThat(result.viewCount()).isEqualTo(999);
        assertThat(result.likeCount()).isEqualTo(7);
        assertThat(result.commentCount()).isEqualTo(2);
        assertThat(result.shareCount()).isNull();
        server.verify();
    }

    @Test void revokedAccessTokenRequiresReauthorizationWithoutLeakingBody() {
        server.expect(requestTo(CHANNEL)).andRespond(withStatus(HttpStatus.UNAUTHORIZED).body("sensitive-access-marker"));
        assertThatThrownBy(() -> client.fetchUserInfo("access"))
                .isInstanceOf(SocialReauthorizationException.class).hasMessageContaining("YouTube")
                .hasMessageNotContaining("sensitive-access-marker").hasNoCause();
    }
}
