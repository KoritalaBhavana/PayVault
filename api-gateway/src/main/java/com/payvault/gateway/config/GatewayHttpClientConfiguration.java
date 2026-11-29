package com.payvault.gateway.config;

import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.springframework.boot.restclient.RestClientCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.HttpComponentsClientHttpRequestFactory;

@Configuration(proxyBeanMethods = false)
public class GatewayHttpClientConfiguration {

	@Bean
	HttpComponentsClientHttpRequestFactory gatewayClientHttpRequestFactory() {
		CloseableHttpClient httpClient = HttpClients.custom()
				.disableContentCompression()
				.build();
		return new HttpComponentsClientHttpRequestFactory(httpClient);
	}

	@Bean
	RestClientCustomizer gatewayAcceptEncodingCustomizer() {
		return builder -> builder.requestInterceptor((request, body, execution) -> {
			request.getHeaders().set(HttpHeaders.ACCEPT_ENCODING, "identity");
			return execution.execute(request, body);
		});
	}
}
