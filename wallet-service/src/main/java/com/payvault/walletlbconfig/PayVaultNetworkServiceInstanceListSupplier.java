package com.payvault.walletlbconfig;

import java.util.List;

import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.loadbalancer.Request;
import org.springframework.cloud.loadbalancer.core.DelegatingServiceInstanceListSupplier;
import org.springframework.cloud.loadbalancer.core.ServiceInstanceListSupplier;

import reactor.core.publisher.Flux;

final class PayVaultNetworkServiceInstanceListSupplier
        extends DelegatingServiceInstanceListSupplier {

    private static final String NETWORK_METADATA_KEY = "payvault-network";

    private final String expectedNetwork;

    PayVaultNetworkServiceInstanceListSupplier(
            ServiceInstanceListSupplier delegate,
            String expectedNetwork) {
        super(delegate);
        this.expectedNetwork = expectedNetwork;
    }

    @Override
    public Flux<List<ServiceInstance>> get() {
        return delegate.get().map(this::filterNetworkInstances);
    }

    @Override
    public Flux<List<ServiceInstance>> get(Request request) {
        return delegate.get(request).map(this::filterNetworkInstances);
    }

    private List<ServiceInstance> filterNetworkInstances(
            List<ServiceInstance> instances) {
        return instances.stream()
                .filter(instance -> expectedNetwork.equals(
                        instance.getMetadata().get(NETWORK_METADATA_KEY)))
                .toList();
    }
}
