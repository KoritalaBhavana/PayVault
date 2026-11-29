package com.payvault.wallet.controller;

import com.payvault.wallet.entity.Wallet;
import com.payvault.wallet.exception.InternalAuthenticationException;
import com.payvault.wallet.service.WalletService;
import com.payvault.wallet.dto.InternalTransferRequest;
import com.payvault.wallet.dto.InternalTransferResponse;
import com.payvault.wallet.service.WalletTransferService;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

@RestController
@RequestMapping("/api/wallet/internal")
public class InternalWalletController {

    private final WalletService walletService;
    private final WalletTransferService walletTransferService;
    private final String internalToken;

    public InternalWalletController(
            WalletService walletService,
            WalletTransferService walletTransferService,
            @Value("${payvault.internal.token}") String internalToken) {
        this.walletService = walletService;
        this.walletTransferService = walletTransferService;
        this.internalToken = internalToken;
    }

    @PostMapping("/transfers")
    public ResponseEntity<InternalTransferResponse> transfer(
            @RequestHeader(value = "X-PayVault-Internal", required = false)
            String providedToken,
            @RequestHeader(value = "Idempotency-Key", required = false)
            String idempotencyKey,
            @RequestBody InternalTransferRequest request) {
        verifyAuthorization(providedToken);
        InternalTransferResponse result =
                walletTransferService.transfer(idempotencyKey, request);
        if ("REJECTED".equals(result.status())) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(result);
        }
        return ResponseEntity.ok(result);
    }

    @GetMapping("/transfers/{idempotencyKey}")
    public ResponseEntity<InternalTransferResponse> getTransferResult(
            @PathVariable String idempotencyKey,
            @RequestHeader(value = "X-PayVault-Internal", required = false)
            String providedToken) {
        verifyAuthorization(providedToken);
        return ResponseEntity.ok(walletTransferService.getResult(idempotencyKey));
    }

    @PutMapping("/deposit/{userId}")
    public ResponseEntity<Wallet> deposit(
            @PathVariable Long userId,
            @RequestParam BigDecimal amount,
            @RequestHeader(value = "X-PayVault-Internal", required = false)
            String providedToken) {

        verifyAuthorization(providedToken);

        return ResponseEntity.ok(walletService.deposit(userId, amount));
    }

    @PutMapping("/withdraw/{userId}")
    public ResponseEntity<Wallet> withdraw(
            @PathVariable Long userId,
            @RequestParam BigDecimal amount,
            @RequestHeader(value = "X-PayVault-Internal", required = false)
            String providedToken) {

        verifyAuthorization(providedToken);

        return ResponseEntity.ok(walletService.withdraw(userId, amount));
    }

    private void verifyAuthorization(String providedToken) {
        if (providedToken == null || internalToken.isBlank()
                || !MessageDigest.isEqual(
                        internalToken.getBytes(StandardCharsets.UTF_8),
                        providedToken.getBytes(StandardCharsets.UTF_8))) {
            throw new InternalAuthenticationException();
        }
    }
}
