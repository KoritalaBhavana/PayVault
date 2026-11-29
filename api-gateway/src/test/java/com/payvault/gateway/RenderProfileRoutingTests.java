package com.payvault.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest(properties = {
		"eureka.client.enabled=false",
		"server.port=0",
		"EUREKA_SERVER_URL=https://eureka.example.test/eureka/",
		"RENDER_EXTERNAL_HOSTNAME=api-gateway.example.test"
})
@ActiveProfiles("render")
class RenderProfileRoutingTests {

	@Autowired
	private Environment environment;

	@DynamicPropertySource
	static void jwtSecret(DynamicPropertyRegistry registry) {
		registry.add("payvault.jwt.secret", JwtTestSecret::value);
	}

	@Test
	void renderOpenApiRoutesUseVerifiedHttpsServiceHosts() {
		assertThat(environment.getProperty(
				"spring.cloud.gateway.server.webmvc.routes[4].uri"))
				.isEqualTo("https://payvault-auth-service.onrender.com");
		assertThat(environment.getProperty(
				"spring.cloud.gateway.server.webmvc.routes[5].uri"))
				.isEqualTo("https://payvault-user-service-koz7.onrender.com");
		assertThat(environment.getProperty(
				"spring.cloud.gateway.server.webmvc.routes[6].uri"))
				.isEqualTo("https://payvault-wallet-service-nbyi.onrender.com");
		assertThat(environment.getProperty(
				"spring.cloud.gateway.server.webmvc.routes[7].uri"))
				.isEqualTo("https://payvault-transaction-service-qmzy.onrender.com");
		assertThat(environment.getProperty(
				"spring.cloud.gateway.server.webmvc.routes[4].predicates[0]"))
				.isEqualTo("Path=/v3/api-docs/auth-service");
		assertThat(environment.getProperty(
				"spring.cloud.gateway.server.webmvc.routes[5].predicates[0]"))
				.isEqualTo("Path=/v3/api-docs/user-service");
		assertThat(environment.getProperty(
				"spring.cloud.gateway.server.webmvc.routes[6].predicates[0]"))
				.isEqualTo("Path=/v3/api-docs/wallet-service");
		assertThat(environment.getProperty(
				"spring.cloud.gateway.server.webmvc.routes[7].predicates[0]"))
				.isEqualTo("Path=/v3/api-docs/transaction-service");
		for (int route = 4; route <= 7; route++) {
			assertThat(environment.getProperty(
					"spring.cloud.gateway.server.webmvc.routes[" + route + "].filters[0]"))
					.isEqualTo("SetPath=/v3/api-docs");
		}
	}

	@Test
	void renderBusinessRoutesRemainEurekaLoadBalanced() {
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
		assertThat(environment.getProperty("springdoc.swagger-ui.urls[0].url"))
				.isEqualTo("/v3/api-docs/auth-service");
	}
}
