package com.payvault.walletlbconfig;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.cloud.client.DefaultServiceInstance;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.loadbalancer.core.ServiceInstanceListSupplier;

import reactor.core.publisher.Flux;

class PayVaultNetworkServiceInstanceListSupplierTest {

    @Test
    void selectsOnlyServiceInstancesAdvertisedOnTheConfiguredNetwork() {
        ServiceInstance dockerInstance = instance(
                "docker", "user-service", 8081, "payvault-internal");
        ServiceInstance hostInstance = instance(
                "host", "DELL.mshome.net", 8091, "local");
        ServiceInstanceListSupplier supplier = supplier(
                List.of(hostInstance, dockerInstance), "payvault-internal");

        assertThat(supplier.get().blockFirst())
                .containsExactly(dockerInstance);
    }

    @Test
    void returnsNoInstancesInsteadOfFallingBackToAnotherNetwork() {
        ServiceInstance hostInstance = instance(
                "host", "DELL.mshome.net", 8091, "local");
        ServiceInstanceListSupplier supplier = supplier(
                List.of(hostInstance), "payvault-internal");

        assertThat(supplier.get().blockFirst()).isEmpty();
    }

    private ServiceInstanceListSupplier supplier(
            List<ServiceInstance> instances,
            String expectedNetwork) {
        ServiceInstanceListSupplier delegate = new ServiceInstanceListSupplier() {
            @Override
            public String getServiceId() {
                return "user-service";
            }

            @Override
            public Flux<List<ServiceInstance>> get() {
                return Flux.just(instances);
            }
        };
        return new PayVaultNetworkServiceInstanceListSupplier(
                delegate, expectedNetwork);
    }

    private ServiceInstance instance(
            String id,
            String host,
            int port,
            String network) {
        return new DefaultServiceInstance(
                id,
                "user-service",
                host,
                port,
                false,
                Map.of("payvault-network", network));
    }
}
