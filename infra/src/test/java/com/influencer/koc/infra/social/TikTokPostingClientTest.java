package com.influencer.koc.infra.social;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class TikTokPostingClientTest {
    @Test
    void readsCreatorPermissionsAndPostingStatus() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        TikTokPostingClient client = new TikTokPostingClient(builder.build(), "https://media.example.org/tiktok/");
        server.expect(requestTo("https://open.tiktokapis.com/v2/post/publish/creator_info/query/"))
                .andExpect(header("Authorization", "Bearer access"))
                .andRespond(withSuccess("{\"data\":{\"creator_username\":\"creator\",\"creator_nickname\":\"Creator\",\"privacy_level_options\":[\"SELF_ONLY\"],\"comment_disabled\":false,\"duet_disabled\":true,\"stitch_disabled\":true,\"max_video_post_duration_sec\":60},\"error\":{\"code\":\"ok\"}}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://open.tiktokapis.com/v2/post/publish/status/fetch/"))
                .andExpect(content().json("{\"publish_id\":\"publish-1\"}"))
                .andRespond(withSuccess("{\"data\":{\"status\":\"PUBLISH_COMPLETE\",\"publicaly_available_post_id\":[\"7713855924397657364\"]},\"error\":{\"code\":\"ok\"}}", MediaType.APPLICATION_JSON));
        var creator = client.getCreatorInfo("access");
        assertThat(creator.username()).isEqualTo("creator");
        assertThat(creator.privacyOptions()).containsExactly("SELF_ONLY");
        assertThat(creator.duetDisabled()).isTrue();
        assertThat(creator.maxVideoDurationSeconds()).isEqualTo(60);
        var status = client.getStatus("access", "publish-1");
        assertThat(status.status()).isEqualTo("PUBLISH_COMPLETE");
        assertThat(status.publicPostIds()).containsExactly("7713855924397657364");
        server.verify();
    }

    @Test
    void rejectsIncompleteCreatorInfo() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        TikTokPostingClient client = new TikTokPostingClient(builder.build(), "https://media.example.org/tiktok/");
        server.expect(requestTo("https://open.tiktokapis.com/v2/post/publish/creator_info/query/"))
                .andRespond(withSuccess("{\"data\":{\"creator_nickname\":\"Creator\"},\"error\":{\"code\":\"ok\"}}", MediaType.APPLICATION_JSON));
        assertThatThrownBy(() -> client.getCreatorInfo("access"))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("incomplete");
    }

    @Test
    void missingPublishScopeRequestsReauthorizationWithoutLeakingErrorBody() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        TikTokPostingClient client = new TikTokPostingClient(builder.build(), "https://media.example.org/tiktok/");
        server.expect(requestTo("https://open.tiktokapis.com/v2/post/publish/creator_info/query/"))
                .andRespond(withStatus(org.springframework.http.HttpStatus.UNAUTHORIZED)
                        .body("{\"error\":{\"code\":\"scope_not_authorized\",\"message\":\"secret-response\"}}")
                        .contentType(MediaType.APPLICATION_JSON));
        assertThatThrownBy(() -> client.getCreatorInfo("access"))
                .isInstanceOf(com.influencer.koc.core.domain.exception.SocialScopeException.class)
                .hasMessageNotContaining("secret-response");
    }

    @Test
    void initializesVideoWithExplicitCreatorSettings() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        TikTokPostingClient client = new TikTokPostingClient(builder.build(), "https://media.example.org/tiktok/");
        server.expect(requestTo("https://open.tiktokapis.com/v2/post/publish/creator_info/query/"))
                .andRespond(withSuccess("{\"data\":{\"creator_nickname\":\"Creator\",\"privacy_level_options\":[\"PUBLIC_TO_EVERYONE\"],\"comment_disabled\":false,\"duet_disabled\":false,\"stitch_disabled\":false,\"max_video_post_duration_sec\":60},\"error\":{\"code\":\"ok\"}}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://open.tiktokapis.com/v2/post/publish/video/init/"))
                .andExpect(header("Authorization", "Bearer access"))
                .andExpect(content().json("{\"post_info\":{\"privacy_level\":\"PUBLIC_TO_EVERYONE\",\"title\":\"caption\",\"disable_comment\":true,\"disable_duet\":true,\"disable_stitch\":true,\"brand_content_toggle\":true,\"brand_organic_toggle\":false,\"is_aigc\":false},\"source_info\":{\"source\":\"PULL_FROM_URL\",\"video_url\":\"https://media.example.org/tiktok/video.mp4?sig=test\"}}"))
                .andRespond(withSuccess("{\"data\":{\"publish_id\":\"publish-1\"},\"error\":{\"code\":\"ok\"}}", MediaType.APPLICATION_JSON));
        var settings = new com.influencer.koc.core.application.port.out.TikTokPostingPort.PostSettings(
                "caption", "PUBLIC_TO_EVERYONE", false, false, false, true, false, true, true, false);
        var request = new com.influencer.koc.core.application.port.out.TikTokPostingPort.DirectPostRequest(
                settings, "https://media.example.org/tiktok/video.mp4?sig=test", false, 20);
        assertThat(client.initDirectPost("access", request)).isEqualTo("publish-1");
        server.verify();
    }

    @Test
    void rejectsMediaOutsideVerifiedPrefixBeforeContactingTikTok() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        TikTokPostingClient client = new TikTokPostingClient(builder.build(), "https://media.example.org/tiktok/");
        var settings = new com.influencer.koc.core.application.port.out.TikTokPostingPort.PostSettings(
                "", "PUBLIC_TO_EVERYONE", false, false, false, false, false, false, true, false);
        var request = new com.influencer.koc.core.application.port.out.TikTokPostingPort.DirectPostRequest(
                settings, "https://media.example.org/tiktok/%2e%2e/private.mp4", false, 20);
        assertThatThrownBy(() -> client.initDirectPost("access", request)).isInstanceOf(IllegalStateException.class);
        server.verify();
    }

    @Test
    void initializesPhotoWithoutVideoOnlyInteractionFields() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        TikTokPostingClient client = new TikTokPostingClient(builder.build(), "https://media.example.org/tiktok/");
        server.expect(requestTo("https://open.tiktokapis.com/v2/post/publish/creator_info/query/"))
                .andRespond(withSuccess("{\"data\":{\"creator_nickname\":\"Creator\",\"privacy_level_options\":[\"PUBLIC_TO_EVERYONE\"],\"comment_disabled\":false,\"duet_disabled\":true,\"stitch_disabled\":true,\"max_video_post_duration_sec\":60},\"error\":{\"code\":\"ok\"}}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://open.tiktokapis.com/v2/post/publish/content/init/"))
                .andExpect(content().json("{\"post_info\":{\"privacy_level\":\"PUBLIC_TO_EVERYONE\",\"description\":\"caption\",\"disable_comment\":true,\"brand_content_toggle\":false,\"brand_organic_toggle\":false},\"source_info\":{\"source\":\"PULL_FROM_URL\",\"photo_images\":[\"https://media.example.org/tiktok/photo.jpg\"],\"photo_cover_index\":0},\"post_mode\":\"DIRECT_POST\",\"media_type\":\"PHOTO\",\"is_aigc\":false}", true))
                .andRespond(withSuccess("{\"data\":{\"publish_id\":\"photo-1\"},\"error\":{\"code\":\"ok\"}}", MediaType.APPLICATION_JSON));
        var settings = new com.influencer.koc.core.application.port.out.TikTokPostingPort.PostSettings(
                "caption", "PUBLIC_TO_EVERYONE", false, false, false, false, false, false, true, false);
        var request = new com.influencer.koc.core.application.port.out.TikTokPostingPort.DirectPostRequest(
                settings, "https://media.example.org/tiktok/photo.jpg", true, null);
        assertThat(client.initDirectPost("access", request)).isEqualTo("photo-1");
        server.verify();
    }
}
