package com.influencer.koc.api.web.error;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;

import static org.assertj.core.api.Assertions.assertThat;

/** MockMvc không áp giới hạn multipart của servlet container nên kiểm handler trực tiếp. */
class GlobalExceptionHandlerMultipartTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void fileQuaLonThi413Req008() {
        var res = handler.handleMaxUpload(new MaxUploadSizeExceededException(12L * 1024 * 1024));
        assertThat(res.getStatusCode().value()).isEqualTo(413);
        assertThat(res.getBody().code()).isEqualTo("REQ_008");
    }

    @Test
    void multipartHongThi400Req002() {
        var res = handler.handleMalformed(new MultipartException("x"), new MockHttpServletRequest("POST", "/api/v1/kyc/verify"));
        assertThat(res.getStatusCode().value()).isEqualTo(400);
        assertThat(res.getBody().code()).isEqualTo("REQ_002");
    }
}
