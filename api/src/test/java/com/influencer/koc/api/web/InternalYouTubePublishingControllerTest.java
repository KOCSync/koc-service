package com.influencer.koc.api.web;

import com.influencer.koc.core.application.service.YouTubePublishingService;
import com.influencer.koc.core.domain.exception.OperationNotPermittedException;
import org.junit.jupiter.api.Test;
import java.util.UUID;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class InternalYouTubePublishingControllerTest {
    private final YouTubePublishingService service = mock(YouTubePublishingService.class);
    private final InternalYouTubePublishingController controller = new InternalYouTubePublishingController(service, "synthetic-internal-secret");
    private final InternalYouTubePublishingController.Request request = new InternalYouTubePublishingController.Request(
            UUID.randomUUID(), UUID.randomUUID(), null, 100, "sensitive-upload-uri", 0, null, null, null, null);

    @Test void missingOrIncorrectSecretCannotReachPublishingService() {
        for (String secret : new String[]{null, "", "incorrect-secret"}) {
            assertThatThrownBy(() -> controller.execute("check", secret, request)).isInstanceOf(OperationNotPermittedException.class);
        }
        verifyNoInteractions(service);
    }

    @Test void authenticatedCheckIsNotCacheableAndDoesNotReturnCredentials() {
        var response = controller.execute("check", "synthetic-internal-secret", request);
        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getHeaders().getCacheControl()).isEqualTo("no-store");
        assertThat(response.getBody()).isEqualTo(java.util.Map.of("ready", true));
        verify(service).check(request.kocId(), request.accountId());
        assertThat(request.toString()).doesNotContain("sensitive-upload-uri");
        assertThat(new InternalYouTubePublishingController.Session("sensitive-upload-uri").toString()).doesNotContain("sensitive-upload-uri");
    }
}
