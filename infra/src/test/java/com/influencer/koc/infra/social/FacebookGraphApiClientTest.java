package com.influencer.koc.infra.social;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class FacebookGraphApiClientTest {

    private final FacebookOAuthProperties props = new FacebookOAuthProperties(
            "test-id", "test-secret", "http://localhost:8087/api/v1/social-accounts/oauth/callback");

    @Test
    void exchangeCode_redirectUriSingleEncoded() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        FacebookGraphApiClient client = new FacebookGraphApiClient(props, builder.build());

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
    void fetchVideoInfo_pagingNextSingleEncoded() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        FacebookGraphApiClient client = new FacebookGraphApiClient(props, builder.build());

        // Trang 1: tra ve paging.next da encode san (co %3D)
        String page1 = """
                {"data":[{"id":"1","message":"post1"}],
                 "paging":{"next":"https://graph.facebook.com/v21.0/me/posts?limit=100&after=abc%3D%3D"}}
                """;
        // Trang 2: bai can tim
        String page2 = """
                {"data":[{"id":"vid1","message":"found"}]}
                """;

        // Mock request 1 — page1 (co next)
        server.expect(request -> {
            // verify page1 URL
        }).andRespond(withSuccess(page1, MediaType.APPLICATION_JSON));

        // Mock request 2 — page2 (paging.next da xu ly)
        server.expect(request2 -> {
            URI uri = request2.getURI();
            String rawQuery = uri.getRawQuery();
            assertThat(rawQuery)
                    .as("paging 'next' URL must not be double-encoded")
                    .doesNotContain("%25");
            if (rawQuery != null) {
                String rawAfter = parseQuery(rawQuery).get("after");
                String decodedAfter = URLDecoder.decode(rawAfter, StandardCharsets.UTF_8);
                assertThat(decodedAfter)
                        .as("decoded 'after' param must be 'abc=='")
                        .isEqualTo("abc==");
            }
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
            // duplicate key — cho phep test
            return Map.of();
        }
    }
}