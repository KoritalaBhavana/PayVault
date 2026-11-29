package com.payvault.transactionservice.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;

@FeignClient(name = "wallet-service", path = "/api/wallet/internal")
public interface WalletClient {

    @PostMapping("/transfers")
    InternalTransferResponse transfer(
            @RequestHeader("X-PayVault-Internal") String internalToken,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @RequestBody InternalTransferRequest request);

    @GetMapping("/transfers/{idempotencyKey}")
    InternalTransferResponse getTransferResult(
            @PathVariable("idempotencyKey") String idempotencyKey,
            @RequestHeader("X-PayVault-Internal") String internalToken);
}
