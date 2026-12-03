package com.influencer.koc.infra.social;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.influencer.koc.core.application.port.out.YouTubePublishingPort.*;
import org.junit.jupiter.api.Test;
import java.net.http.*;
import java.time.Instant;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class YouTubePublishingClientTest {
    private final YouTubeQuotaBudget budget = mock(YouTubeQuotaBudget.class);
    private final HttpClient http = mock(HttpClient.class);
    private final YouTubePublishingClient client = new YouTubePublishingClient(budget, new ObjectMapper(), http);
    private final String session = "https://www.googleapis.com/upload/youtube/v3/videos?uploadType=resumable&upload_id=synthetic";
    private final UUID koc = UUID.randomUUID();
    @SuppressWarnings("unchecked")
    private void respond(int code, String body, Map<String,List<String>> headers) throws Exception {
        HttpResponse<String> r = mock(HttpResponse.class);
        when(r.statusCode()).thenReturn(code); when(r.body()).thenReturn(body);
        when(r.headers()).thenReturn(HttpHeaders.of(headers, (a,b) -> true));
        when(http.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenReturn(r);
    }
    @Test void initReservesQuotaAndPersistsOnlyAnApprovedGoogleDestination() throws Exception {
        respond(200, "", Map.of("Location",List.of(session)));
        assertThat(client.initiate(koc,"synthetic-token",new Settings("Title","Description","private",false,false,true),1024)).isEqualTo(session);
        var order = inOrder(budget,http); order.verify(budget).takeUpload(koc); order.verify(http).send(any(),any());
        var request = org.mockito.ArgumentCaptor.forClass(HttpRequest.class); verify(http).send(request.capture(),any());
        assertThat(request.getValue().headers().firstValue("X-Upload-Content-Length")).contains("1024");
        assertThat(request.getValue().method()).isEqualTo("POST");
    }
    @Test void rejectsSsrfOrMalformedSessionBeforeHttp() {
        for (String url : List.of("http://www.googleapis.com/upload/youtube/v3/videos?upload_id=x",
                "https://www.googleapis.com.evil.test/upload/youtube/v3/videos?upload_id=x",
                "https://127.0.0.1/upload/youtube/v3/videos?upload_id=x",
                "https://user@www.googleapis.com/upload/youtube/v3/videos?upload_id=x",
                "https://www.googleapis.com:444/upload/youtube/v3/videos?upload_id=x",
                "https://www.googleapis.com/upload/youtube/v3/../videos?upload_id=x",
                "https://www.googleapis.com/upload/youtube/v3/videos",session+"#fragment")) {
            assertThatThrownBy(() -> client.probe("token",url,100)).isInstanceOf(Failure.class).hasMessage("INVALID_UPLOAD_SESSION");
        }
        verifyNoInteractions(http);
    }
    @Test void interruptedUploadUsesServerOffsetInsteadOfRestarting() throws Exception {
        respond(308,"",Map.of("Range",List.of("bytes=0-524287")));
        assertThat(client.probe("token",session,1048576)).isEqualTo(new Progress(524288,null));
        assertThat(client.upload("token",session,1048576,524288,new byte[524288])).isEqualTo(new Progress(524288,null));
        verifyNoInteractions(budget);
    }
    @Test void completedProbeRecoversVideoIdAfterLostFinalResponse() throws Exception {
        respond(201,"{\"id\":\"abcdefghijk\"}",Map.of());
        assertThat(client.probe("token",session,100)).isEqualTo(new Progress(100,"abcdefghijk"));
    }
    @Test void projectQuotaFailureBlocksOnlyTheRelevantBucket() throws Exception {
        respond(403,"{\"error\":{\"errors\":[{\"reason\":\"quotaExceeded\"}]}}",Map.of());
        when(budget.resetAt()).thenReturn(Instant.parse("2026-12-03T08:00:00Z"));
        assertThatThrownBy(() -> client.probe("token",session,100)).isInstanceOf(Failure.class).hasMessage("QUOTA_UPLOAD");
        verify(budget).block("UPLOAD");
    }
    @Test void channelUploadLimitDoesNotBlockOtherKocs() throws Exception {
        respond(403,"{\"error\":{\"errors\":[{\"reason\":\"uploadLimitExceeded\"}]}}",Map.of());
        assertThatThrownBy(() -> client.probe("token",session,100)).isInstanceOf(Failure.class).hasMessage("QUOTA_ACCOUNT");
        verify(budget,never()).block(anyString());
    }
    @Test void transientHtmlErrorCanBeResumedWithoutLeakingBody() throws Exception {
        respond(503,"secret-signed-uri-token-marker",Map.of());
        assertThatThrownBy(() -> client.probe("token",session,100)).isInstanceOf(Failure.class)
                .hasMessage("UPSTREAM_TEMPORARY").hasMessageNotContaining("secret");
    }
    @Test void missingAnalyticsDaysDoNotBecomeZeroRows() throws Exception {
        respond(200,"{\"columnHeaders\":[{\"name\":\"day\"},{\"name\":\"views\"},{\"name\":\"estimatedMinutesWatched\"},{\"name\":\"averageViewDuration\"},{\"name\":\"shares\"}]}",Map.of());
        assertThat(client.analytics("token","abcdefghijk","2026-11-01","2026-11-30")).isEmpty();
    }
}
