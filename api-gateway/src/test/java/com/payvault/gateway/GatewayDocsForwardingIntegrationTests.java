package com.payvault.gateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = {
		"eureka.client.enabled=false",
		"server.port=0",
		"EUREKA_SERVER_URL=http://localhost:8761/eureka/",
		"RENDER_EXTERNAL_HOSTNAME=localhost"
})
@ActiveProfiles("render")
@AutoConfigureMockMvc
class GatewayDocsForwardingIntegrationTests {

	private static final AtomicReference<String> FORWARDED_PATH =
			new AtomicReference<>();
	private static final AtomicReference<String> FORWARDED_ACCEPT_ENCODING =
			new AtomicReference<>();
	private static final AtomicBoolean SEND_BROTLI_RESPONSE =
			new AtomicBoolean();
	private static final HttpServer DOWNSTREAM = startDownstream();

	@Autowired
	private MockMvc mockMvc;

	@DynamicPropertySource
	static void downstreamUri(DynamicPropertyRegistry registry) {
		registry.add(
				"payvault.gateway.openapi.auth-uri",
				() -> "http://127.0.0.1:" + DOWNSTREAM.getAddress().getPort());
		registry.add(
				"payvault.gateway.openapi.user-uri",
				() -> "http://127.0.0.1:" + DOWNSTREAM.getAddress().getPort());
		registry.add(
				"payvault.gateway.openapi.wallet-uri",
				() -> "http://127.0.0.1:" + DOWNSTREAM.getAddress().getPort());
		registry.add(
				"payvault.gateway.openapi.transaction-uri",
				() -> "http://127.0.0.1:" + DOWNSTREAM.getAddress().getPort());
		registry.add(
				"payvault.gateway.business.auth-uri",
				() -> "http://127.0.0.1:" + DOWNSTREAM.getAddress().getPort());
		registry.add("payvault.jwt.secret", JwtTestSecret::value);
	}

	@AfterAll
	static void stopDownstream() {
		DOWNSTREAM.stop(0);
	}

	@Test
	void unauthenticatedDocsRequestReachesDownstreamAtRewrittenPath()
			throws Exception {
		FORWARDED_PATH.set(null);
		SEND_BROTLI_RESPONSE.set(false);

		for (String service : List.of(
				"auth-service",
				"user-service",
				"wallet-service",
				"transaction-service")) {
			mockMvc.perform(get("/v3/api-docs/" + service))
					.andExpect(status().isOk())
					.andExpect(content().contentTypeCompatibleWith(
							MediaType.APPLICATION_JSON))
					.andExpect(jsonPath("$.source").value("mock-downstream"));

			assertThat(FORWARDED_PATH.get()).isEqualTo("/v3/api-docs");
		}
	}

	@Test
	void brotliResponseIsRelayedAndOutboundEncodingIsControlledByGateway()
			throws Exception {
		FORWARDED_PATH.set(null);
		FORWARDED_ACCEPT_ENCODING.set(null);
		SEND_BROTLI_RESPONSE.set(true);

		mockMvc.perform(get("/v3/api-docs/auth-service")
						.header("Accept-Encoding", "gzip, deflate, br"))
				.andExpect(status().isOk())
				.andExpect(content().contentTypeCompatibleWith(
						MediaType.APPLICATION_JSON))
				.andExpect(content().bytes(new byte[] {0x3b}))
				.andExpect(result -> assertThat(
						result.getResponse().getHeader("Content-Encoding"))
						.isEqualTo("br"));

		assertThat(FORWARDED_PATH.get()).isEqualTo("/v3/api-docs");
		assertThat(FORWARDED_ACCEPT_ENCODING.get()).isEqualTo("identity");
	}

	@Test
	void businessApiRouteForwardsToItsDownstreamAndProtectedRouteStillNeedsJwt()
			throws Exception {
		FORWARDED_PATH.set(null);
		SEND_BROTLI_RESPONSE.set(false);

		mockMvc.perform(get("/api/auth/test"))
				.andExpect(status().isOk())
				.andExpect(content().string("auth-test-ok"));
		assertThat(FORWARDED_PATH.get()).isEqualTo("/api/auth/test");

		FORWARDED_PATH.set(null);
		mockMvc.perform(get("/api/auth/me"))
				.andExpect(status().isUnauthorized());
		assertThat(FORWARDED_PATH.get()).isNull();
	}

	private static HttpServer startDownstream() {
		try {
			HttpServer server = HttpServer.create(
					new InetSocketAddress("127.0.0.1", 0), 0);
			server.createContext("/", exchange -> {
				FORWARDED_PATH.set(exchange.getRequestURI().getPath());
				FORWARDED_ACCEPT_ENCODING.set(
						exchange.getRequestHeaders().getFirst("Accept-Encoding"));
				byte[] body;
				if (SEND_BROTLI_RESPONSE.get()) {
					body = new byte[] {0x3b};
					exchange.getResponseHeaders().set("Content-Encoding", "br");
					exchange.getResponseHeaders().set(
							"Content-Type", MediaType.APPLICATION_JSON_VALUE);
				} else if ("/v3/api-docs".equals(
						exchange.getRequestURI().getPath())) {
					body = """
							{"openapi":"3.1.0","source":"mock-downstream"}
							""".strip().getBytes(StandardCharsets.UTF_8);
					exchange.getResponseHeaders().set(
							"Content-Type", MediaType.APPLICATION_JSON_VALUE);
				} else {
					body = "auth-test-ok".getBytes(StandardCharsets.UTF_8);
					exchange.getResponseHeaders().set(
							"Content-Type", MediaType.TEXT_PLAIN_VALUE);
				}
				exchange.sendResponseHeaders(200, body.length);
				try (var output = exchange.getResponseBody()) {
					output.write(body);
				}
			});
			server.start();
			return server;
		} catch (IOException exception) {
			throw new ExceptionInInitializerError(exception);
		}
	}
}
