
package com.payvault.transactionservice.client;

import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;

@Component
public class WalletClient {

    private final RestClient walletRestClient;

    public WalletClient(RestClient walletRestClient) {
        this.walletRestClient = walletRestClient;
    }

    public String getWallet(Long userId, String token) {

        return walletRestClient
                .get()
                .uri("/api/wallet/user/{userId}", userId)
                .header("Authorization", token)
                .retrieve()
                .body(String.class);
    }

    public String withdraw(
            Long userId,
            BigDecimal amount,
            String token) {

        return walletRestClient
                .put()
                .uri(uriBuilder -> uriBuilder
                        .path("/api/wallet/withdraw/{userId}")
                        .queryParam("amount", amount)
                        .build(userId))
                .header("Authorization", token)
                .retrieve()
                .body(String.class);
    }

    public String deposit(
            Long userId,
            BigDecimal amount,
            String token) {

        return walletRestClient
                .put()
                .uri(uriBuilder -> uriBuilder
                        .path("/api/wallet/deposit/{userId}")
                        .queryParam("amount", amount)
                        .build(userId))
                .header("Authorization", token)
                .retrieve()
                .body(String.class);
    }
}