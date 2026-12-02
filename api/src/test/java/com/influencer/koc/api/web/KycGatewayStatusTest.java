package com.influencer.koc.api.web;

import com.influencer.koc.api.web.error.GlobalExceptionHandler;
import com.influencer.koc.core.domain.exception.KycGatewayException;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class KycGatewayStatusTest {
    @Test
    void serviceUnavailableDoesNotBecomeGenericInternalServerError() {
        var response = new GlobalExceptionHandler().handleKycGateway(new KycGatewayException("safe", 503, null));
        assertThat(response.getStatusCode().value()).isEqualTo(503);
        assertThat(response.getBody().code()).isEqualTo("SYS_003");
    }

    @Test
    void gatewayErrorsPreserveTheirHttpMeaning() {
        var handler = new GlobalExceptionHandler();
        for (int status : new int[]{502, 504, 500, 409}) {
            var response = handler.handleKycGateway(new KycGatewayException("safe", status, null));
            assertThat(response.getStatusCode().value()).isEqualTo(status);
        }
    }
}
