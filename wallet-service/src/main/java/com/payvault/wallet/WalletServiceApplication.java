package com.payvault.wallet;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.loadbalancer.annotation.LoadBalancerClient;
import org.springframework.cloud.openfeign.EnableFeignClients;

@SpringBootApplication
@EnableFeignClients
@LoadBalancerClient(
        name = "user-service",
        configuration = com.payvault.walletlbconfig.UserServiceLoadBalancerConfiguration.class)
public class WalletServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(
                WalletServiceApplication.class,
                args
        );
    }
}