package com.payvault.eureka;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("render")
@TestPropertySource(properties = {
        "spring.security.user.name=registry-test",
        "spring.security.user.password=registry-test-password"
})
class EurekaSecurityIntegrationTests {

    @LocalServerPort
    private int port;

    private final HttpClient httpClient = HttpClient.newHttpClient();

    @Test
    void healthCheckIsPublic() throws Exception {
        HttpResponse<String> response = sendGet("/actuator/health", null);

        assertThat(response.statusCode()).isEqualTo(200);
    }

    @Test
    void serviceRegistryRequiresBasicAuthentication() throws Exception {
        assertThat(sendGet("/eureka/apps", null).statusCode()).isEqualTo(401);

        String basicCredentials = Base64.getEncoder().encodeToString(
                "registry-test:registry-test-password".getBytes(StandardCharsets.UTF_8));
        assertThat(sendGet("/eureka/apps", "Basic " + basicCredentials).statusCode())
                .isEqualTo(200);
    }

    private HttpResponse<String> sendGet(String path, String authorization) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + path))
                .GET();
        if (authorization != null) {
            request.header("Authorization", authorization);
        }
        return httpClient.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}
