package com.payvault.gateway;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;

import java.time.Instant;
import java.util.Date;

import jakarta.servlet.DispatcherType;
import javax.crypto.SecretKey;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsInAnyOrder;

@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
@Import(ApiGatewayApplicationTests.ProtectedTestController.class)
class ApiGatewayApplicationTests {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private Environment environment;

	@DynamicPropertySource
	static void jwtSecret(DynamicPropertyRegistry registry) {
		registry.add("payvault.jwt.secret", JwtTestSecret::value);
	}

	@Test
	void contextLoads() {
	}

	@Test
	void routesAreConfiguredForEurekaLoadBalancedServiceDiscovery() {
		assertThat(environment.getProperty(
				"spring.cloud.gateway.server.webmvc.routes[0].uri"))
				.isEqualTo("lb://AUTH-SERVICE");
		assertThat(environment.getProperty(
				"spring.cloud.gateway.server.webmvc.routes[1].uri"))
				.isEqualTo("lb://USER-SERVICE");
		assertThat(environment.getProperty(
				"spring.cloud.gateway.server.webmvc.routes[2].uri"))
				.isEqualTo("lb://WALLET-SERVICE");
		assertThat(environment.getProperty(
				"spring.cloud.gateway.server.webmvc.routes[3].uri"))
				.isEqualTo("lb://TRANSACTION-SERVICE");
		assertThat(environment.getProperty(
				"spring.cloud.gateway.server.webmvc.routes[4].filters[0]"))
				.isEqualTo("SetPath=/v3/api-docs");
		assertThat(environment.getProperty(
				"spring.cloud.gateway.server.webmvc.routes[5].filters[0]"))
				.isEqualTo("SetPath=/v3/api-docs");
		assertThat(environment.getProperty(
				"spring.cloud.gateway.server.webmvc.routes[6].filters[0]"))
				.isEqualTo("SetPath=/v3/api-docs");
		assertThat(environment.getProperty(
				"spring.cloud.gateway.server.webmvc.routes[7].filters[0]"))
				.isEqualTo("SetPath=/v3/api-docs");
		assertThat(environment.getProperty("springdoc.swagger-ui.urls[0].url"))
				.isEqualTo("/v3/api-docs/auth-service");
		assertThat(environment.getProperty("springdoc.swagger-ui.urls[3].url"))
				.isEqualTo("/v3/api-docs/transaction-service");
		assertThat(environment.getProperty(
				"eureka.client.fetch-registry", Boolean.class)).isTrue();
	}

	@Test
	void rootRedirectsToSwaggerUiWithoutAuthentication() throws Exception {
		mockMvc.perform(get("/"))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/swagger-ui.html"));

		mockMvc.perform(get("/swagger-ui/index.html"))
				.andExpect(status().isOk());
	}

	@Test
	void swaggerConfigurationListsAllFourServiceSpecs() throws Exception {
		mockMvc.perform(get("/v3/api-docs/swagger-config"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.urls.length()").value(4))
				.andExpect(jsonPath("$.urls[0].url")
						.value("/v3/api-docs/auth-service"))
				.andExpect(jsonPath("$.urls[*].url", containsInAnyOrder(
						"/v3/api-docs/auth-service",
						"/v3/api-docs/user-service",
						"/v3/api-docs/wallet-service",
						"/v3/api-docs/transaction-service")));
	}

	@Test
	void serviceOpenApiRoutesDoNotRequireJwt() {
		assertUnauthenticatedOpenApiRouteReachesService(
				"/v3/api-docs/auth-service", "AUTH-SERVICE");
		assertUnauthenticatedOpenApiRouteReachesService(
				"/v3/api-docs/user-service", "USER-SERVICE");
		assertUnauthenticatedOpenApiRouteReachesService(
				"/v3/api-docs/wallet-service", "WALLET-SERVICE");
		assertUnauthenticatedOpenApiRouteReachesService(
				"/v3/api-docs/transaction-service", "TRANSACTION-SERVICE");
	}

	@Test
	void invalidBearerTokenDoesNotBlockPublicOpenApiRoute() {
		assertThatThrownBy(() -> mockMvc.perform(
						get("/v3/api-docs/auth-service")
								.header("Authorization", "Bearer invalid.token.value")))
				.hasRootCauseInstanceOf(HttpServerErrorException.class)
				.hasRootCauseMessage(
						"503 Unable to find instance for AUTH-SERVICE");
	}

	private void assertUnauthenticatedOpenApiRouteReachesService(
			String path,
			String serviceName) {
		assertThatThrownBy(() -> mockMvc.perform(get(path)))
				.hasRootCauseInstanceOf(HttpServerErrorException.class)
				.hasRootCauseMessage(
						"503 Unable to find instance for " + serviceName);
	}

	@Test
	void actuatorHealthIsPublicAndContainsOnlyBasicStatus() throws Exception {
		mockMvc.perform(get("/actuator/health"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("UP"))
				.andExpect(jsonPath("$.components").doesNotExist());

		mockMvc.perform(get("/api/users/me"))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void internalUserStatusIsNotReachableThroughGateway() throws Exception {
		mockMvc.perform(get("/api/users/internal/12/status"))
				.andExpect(status().isUnauthorized());
		mockMvc.perform(options("/api/users/internal/12/status"))
				.andExpect(status().isUnauthorized());

		mockMvc.perform(get("/api/users/internal/12/status")
						.header("Authorization", "Bearer " + validJwt()))
				.andExpect(status().isForbidden());

		mockMvc.perform(get("/api/wallet/internal/deposit/12")
						.header("Authorization", "Bearer " + validJwt()))
				.andExpect(status().isForbidden());

		mockMvc.perform(post("/api/users/internal")
						.header("Authorization", "Bearer " + validJwt())
						.header("X-Internal-Token", "not-a-public-route")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{}"))
				.andExpect(status().isForbidden());
	}

	@Test
	void missingInvalidAndExpiredTokensReturnUnauthorizedOnProtectedPaths()
			throws Exception {
		mockMvc.perform(get("/gateway-test/protected"))
				.andExpect(status().isUnauthorized());
		mockMvc.perform(get("/gateway-test/protected")
						.header("Authorization", "Bearer invalid.token.value"))
				.andExpect(status().isUnauthorized());
		mockMvc.perform(get("/gateway-test/protected")
						.header("Authorization", "Bearer " + expiredJwt()))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void errorDispatchIsPermittedButNormalProtectedRequestsStillRequireJwt()
			throws Exception {
		mockMvc.perform(get("/gateway-test/protected")
						.with(request -> {
							request.setDispatcherType(DispatcherType.ERROR);
							return request;
						}))
				.andExpect(status().isOk())
				.andExpect(content().string("authenticated"));

		mockMvc.perform(get("/gateway-test/protected"))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void validAuthStyleJwtContinuesThroughProtectedPublicFacingPaths()
			throws Exception {
		mockMvc.perform(get("/gateway-test/protected")
						.header("Authorization", "Bearer " + validJwt()))
				.andExpect(status().isOk())
				.andExpect(content().string("authenticated"));
	}

	@Test
	void loginAndSignupRemainReachableWithoutJwt() throws Exception {
		assertUnauthenticatedAuthRouteReachesDownstream("/api/auth/login");
		assertUnauthenticatedAuthRouteReachesDownstream("/api/auth/signup");
	}

	private void assertUnauthenticatedAuthRouteReachesDownstream(String path) {
		assertThatThrownBy(() -> mockMvc.perform(post(path)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{}")))
				.hasRootCauseInstanceOf(HttpServerErrorException.class)
				.hasRootCauseMessage("503 Unable to find instance for AUTH-SERVICE");
	}

	private String validJwt() {
		return jwt(Instant.now().plusSeconds(600));
	}

	private String expiredJwt() {
		return jwt(Instant.now().minusSeconds(60));
	}

	private String jwt(Instant expiresAt) {
		SecretKey key = Keys.hmacShaKeyFor(
				Decoders.BASE64.decode(JwtTestSecret.value()));
		Instant issuedAt = expiresAt.isBefore(Instant.now())
				? expiresAt.minusSeconds(120)
				: Instant.now();
		return Jwts.builder()
				.subject("gateway-test@example.test")
				.claim("userId", 12L)
				.issuedAt(Date.from(issuedAt))
				.expiration(Date.from(expiresAt))
				.signWith(key)
				.compact();
	}

	@RestController
	static class ProtectedTestController {
		@GetMapping("/gateway-test/protected")
		String protectedEndpoint() {
			return "authenticated";
		}
	}
}
