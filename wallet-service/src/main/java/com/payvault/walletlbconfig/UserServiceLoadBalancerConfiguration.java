package com.payvault.walletlbconfig;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.loadbalancer.core.ServiceInstanceListSupplier;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class UserServiceLoadBalancerConfiguration {

    @Bean
    ServiceInstanceListSupplier userServiceInstanceListSupplier(
            ConfigurableApplicationContext context,
            @Value("${payvault.eureka.network:local}") String expectedNetwork) {
        ServiceInstanceListSupplier discoverySupplier =
                ServiceInstanceListSupplier.builder()
                        .withBlockingDiscoveryClient()
                        .withCaching()
                        .build(context);

        return new PayVaultNetworkServiceInstanceListSupplier(
                discoverySupplier, expectedNetwork);
    }
}
