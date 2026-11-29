package com.payvault.eureka;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class EurekaServerApplicationTests {

	@Autowired
	private Environment environment;

	@Test
	void contextLoads() {
	}

	@Test
	void serverRunsOnConfiguredPortWithoutRegisteringAsItsOwnClient() {
		assertThat(environment.getProperty("server.port")).isEqualTo("8761");
		assertThat(environment.getProperty(
				"eureka.client.register-with-eureka", Boolean.class)).isFalse();
		assertThat(environment.getProperty(
				"eureka.client.fetch-registry", Boolean.class)).isFalse();
		assertThat(EurekaServerApplication.class
				.isAnnotationPresent(
						org.springframework.cloud.netflix.eureka.server.EnableEurekaServer.class))
				.isTrue();
	}

}
