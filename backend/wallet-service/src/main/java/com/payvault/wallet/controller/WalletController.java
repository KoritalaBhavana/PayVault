
package com.payvault.wallet.controller;

import com.payvault.wallet.entity.Wallet;
import com.payvault.wallet.service.WalletService;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;

@RestController
@RequestMapping("/api/wallet")
public class WalletController {

    private final WalletService walletService;

    public WalletController(WalletService walletService) {
        this.walletService = walletService;
    }

    // Test endpoint
    @GetMapping("/test")
    public String test() {
        return "Wallet Service is working through API Gateway!";
    }

    // Create wallet
    @PostMapping("/create/{userId}")
    public ResponseEntity<Wallet> createWallet(
            @PathVariable Long userId) {

        Wallet wallet = walletService.createWallet(userId);

        return ResponseEntity.ok(wallet);
    }

    // Get wallet
    @GetMapping("/user/{userId}")
    public ResponseEntity<Wallet> getWallet(
            @PathVariable Long userId) {

        Wallet wallet =
                walletService.getWalletByUserId(userId);

        return ResponseEntity.ok(wallet);
    }

    // Deposit money
    @PutMapping("/deposit/{userId}")
    public ResponseEntity<Wallet> deposit(
            @PathVariable Long userId,
            @RequestParam BigDecimal amount) {

        Wallet wallet =
                walletService.deposit(userId, amount);

        return ResponseEntity.ok(wallet);
    }

    // Withdraw money
    @PutMapping("/withdraw/{userId}")
    public ResponseEntity<Wallet> withdraw(
            @PathVariable Long userId,
            @RequestParam BigDecimal amount) {

        Wallet wallet =
                walletService.withdraw(userId, amount);

        return ResponseEntity.ok(wallet);
    }
}