package com.influencer.koc.infra.kyc;

import com.influencer.koc.core.domain.exception.KycGatewayException;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import static org.assertj.core.api.Assertions.*;

class HostedKycGatewayHttpTest {
    private HttpServer server;

    private KycServiceAdapter stub(int status, String body) throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/kyc/api/v1/internal/sessions/", exchange -> {
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            try (var output = exchange.getResponseBody()) { output.write(bytes); }
        });
        server.start();
        return new KycServiceAdapter("http://127.0.0.1:" + server.getAddress().getPort() + "/kyc", "synthetic-internal-secret");
    }

    @AfterEach
    void stop() { if (server != null) server.stop(0); }

    @Test
    void actualInternalRecordMapsToSandboxSessionDespiteExtraFields() throws Exception {
        var adapter = stub(200, """
                {"kocId":"synthetic-koc","reservationId":"synthetic-reservation","environment":"sandbox",
                 "sessionId":"synthetic-session","url":"https://verify.didit.me/session/synthetic",
                 "status":"NOT_STARTED","expiresAt":"2026-12-30T08:00:00Z","documentHash":null}
                """);
        var session = adapter.startSession(UUID.randomUUID());
        assertThat(session.status()).isEqualTo("SANDBOX_NOT_STARTED");
        assertThat(session.sessionId()).isEqualTo("synthetic-session");
        assertThat(session.url()).isEqualTo("https://verify.didit.me/session/synthetic");
    }

    @Test
    void upstreamDisabledServiceRemains503AndDoesNotLeakResponseBody() throws Exception {
        var adapter = stub(503, "{\"code\":\"KYC_HTTP_503\",\"message\":\"private-provider-detail\"}");
        assertThatThrownBy(() -> adapter.startSession(UUID.randomUUID()))
                .isInstanceOfSatisfying(KycGatewayException.class, error -> {
                    assertThat(error.getHttpStatus()).isEqualTo(503);
                    assertThat(error.getMessage()).doesNotContain("private-provider-detail");
                });
    }

    @Test
    void internalAuthenticationFailureDoesNotLogTheUserOut() throws Exception {
        var adapter = stub(401, "{\"message\":\"private-auth-detail\"}");
        assertThatThrownBy(() -> adapter.startSession(UUID.randomUUID()))
                .isInstanceOfSatisfying(KycGatewayException.class, error -> {
                    assertThat(error.getHttpStatus()).isEqualTo(502);
                    assertThat(error.getMessage()).doesNotContain("private-auth-detail");
                });
    }
}
