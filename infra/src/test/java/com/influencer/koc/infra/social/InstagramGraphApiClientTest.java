package com.influencer.koc.infra.social;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class InstagramGraphApiClientTest {

    private final InstagramOAuthProperties props = new InstagramOAuthProperties(
            "test-id", "test-secret", "http://localhost:8087/api/v1/social-accounts/oauth/callback");

    @Test
    void exchangeCode_redirectUriSingleEncoded() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        InstagramGraphApiClient client = new InstagramGraphApiClient(props, builder.build());

        server.expect(request -> {
            String query = request.getURI().getRawQuery();
            Map<String, String> params = parseQuery(query);
            String rawRedirectUri = params.get("redirect_uri");
            String decoded = URLDecoder.decode(rawRedirectUri, StandardCharsets.UTF_8);

            assertThat(rawRedirectUri)
                    .as("redirect_uri must be single-encoded, not containing %%25")
                    .doesNotContain("%25");
            assertThat(decoded)
                    .as("decoded redirect_uri must match original URI")
                    .isEqualTo("http://localhost:8087/api/v1/social-accounts/oauth/callback");
        }).andRespond(withSuccess(
                "{\"access_token\":\"tok\",\"expires_in\":3600}",
                MediaType.APPLICATION_JSON));

        client.exchangeCode("test-code", null);
        server.verify();
    }

    @Test
    void fetchVideoInfo_cursorAfterSingleEncoded() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        InstagramGraphApiClient client = new InstagramGraphApiClient(props, builder.build());

        String page1 = """
                {"data":[{"id":"1","caption":"post1","permalink":"https://ig.com/p/1"}],
                 "paging":{"cursors":{"after":"cursor=="}}}
                """;
        String page2 = """
                {"data":[{"id":"vid1","caption":"found","permalink":"https://ig.com/p/1"}]}
                """;

        // Request 1: /me/accounts (resolveIgAccount)
        server.expect(request -> request.getURI().getPath().contains("/v21.0/me/accounts"))
                .andRespond(withSuccess("""
                        {"data":[{"id":"123","name":"Page",
                          "instagram_business_account":{"username":"iguser","followers_count":100}}]}
                        """, MediaType.APPLICATION_JSON));

        // Request 2: /media page 1 (khong co after)
        server.expect(request2 -> {
            assertThat(request2.getURI().getRawQuery())
                    .doesNotContain("after=");
        }).andRespond(withSuccess(page1, MediaType.APPLICATION_JSON));

        // Request 3: /media page 2 (co after=cursor== raw)
        server.expect(request3 -> {
            String rawQuery = request3.getURI().getRawQuery();
            assertThat(rawQuery).contains("after=");
            assertThat(rawQuery).doesNotContain("%25");
            // URI.create khong encode them — cursor== raw duoc giu nguyen
            Map<String, String> params = parseQuery(rawQuery);
            assertThat(params).containsKey("after");
            String rawAfter = params.get("after");
            assertThat(rawAfter)
                    .as("raw after param must be 'cursor==' (URI.create passes raw)")
                    .isEqualTo("cursor==");
            String decoded = URLDecoder.decode(rawAfter, StandardCharsets.UTF_8);
            assertThat(decoded)
                    .as("decoded after must be cursor==")
                    .isEqualTo("cursor==");
        }).andRespond(withSuccess(page2, MediaType.APPLICATION_JSON));

        client.fetchVideoInfo("dummy-token", "vid1");
        server.verify();
    }

    private static Map<String, String> parseQuery(String query) {
        if (query == null || query.isBlank()) return Map.of();
        try {
            return java.util.Arrays.stream(query.split("&"))
                    .map(pair -> pair.split("=", 2))
                    .collect(java.util.stream.Collectors.toMap(
                            kv -> kv[0],
                            kv -> kv.length > 1 ? kv[1] : ""));
        } catch (IllegalStateException e) {
            return Map.of();
        }
    }
}