package com.connectly.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Some errors are produced by Tomcat itself, before Spring or any filter runs, so only a real HTTP
 * request to a real server can show what the client sees.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"app.seed.enabled=false", "app.rate-limit.enabled=false"})
class TomcatErrorPageTest {

    @LocalServerPort
    int port;

    private final HttpClient client = HttpClient.newHttpClient();

    @Test
    void anInvalidUriGetsTheJsonErrorShapeAndNoServerVersion() throws Exception {
        HttpResponse<String> response = get("/api/rooms/%00");

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.headers().firstValue("Content-Type")).hasValueSatisfying(type -> assertThat(type).startsWith("application/json"));
        assertThat(response.body()).contains("\"status\":400").contains("\"error\":\"Bad Request\"");
        assertNothingAboutTheServer(response);
    }

    @Test
    void requestHeadersThatAreTooLargeGetTheSameTreatment() throws Exception {
        HttpResponse<String> response = get("/api/rooms?q=" + "a".repeat(20_000));

        assertThat(response.statusCode()).isBetween(400, 431);
        assertThat(response.headers().firstValue("Content-Type")).hasValueSatisfying(type -> assertThat(type).startsWith("application/json"));
        assertNothingAboutTheServer(response);
    }

    @Test
    void aBrokenPercentEscapeIsRefusedWithAnErrorNotAServerCrash() throws Exception {
        // Java's own URI class refuses to build such a URL, so send the raw request over a socket.
        String reply = rawRequest("GET /api/rooms?q=% HTTP/1.1");

        assertThat(reply).startsWith("HTTP/1.1 400");
        assertThat(reply).contains("Malformed request URL").doesNotContain("Tomcat").doesNotContain("Exception");
        assertThat(rawRequest("GET /api/rooms?q=%zz&page=1 HTTP/1.1")).startsWith("HTTP/1.1 400");
        assertThat(rawRequest("GET /api/rooms?q=a%00b HTTP/1.1")).startsWith("HTTP/1.1 400");
    }

    @Test
    void ordinaryErrorsKeepTheirShapeAndAddNoServerHeader() throws Exception {
        HttpResponse<String> response = get("/api/auth/me");

        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(response.body()).contains("\"message\":\"Authentication required\"");
        assertThat(response.headers().firstValue("Server")).isEmpty();
        assertThat(response.headers().firstValue("X-Powered-By")).isEmpty();
    }

    private String rawRequest(String requestLine) throws Exception {
        try (java.net.Socket socket = new java.net.Socket("localhost", port)) {
            socket.setSoTimeout(10_000);
            socket.getOutputStream().write((requestLine + "\r\nHost: localhost\r\nConnection: close\r\n\r\n")
                    .getBytes(java.nio.charset.StandardCharsets.ISO_8859_1));
            socket.getOutputStream().flush();
            return new String(socket.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        }
    }

    private HttpResponse<String> get(String path) throws Exception {
        return client.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).GET().build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private void assertNothingAboutTheServer(HttpResponse<String> response) {
        assertThat(response.body()).doesNotContain("Tomcat").doesNotContain("Apache").doesNotContain("Exception")
                .doesNotContain("java.").doesNotContain("<html");
        assertThat(response.headers().firstValue("Server")).isEmpty();
    }
}
