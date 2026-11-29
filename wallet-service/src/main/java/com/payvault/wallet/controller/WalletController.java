package com.payvault.wallet.controller;

import com.payvault.wallet.entity.Wallet;
import com.payvault.wallet.exception.ForbiddenException;
import com.payvault.wallet.service.WalletService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;

@RestController
@RequestMapping("/api/wallet")
@SecurityRequirement(name = "bearerAuth")
public class WalletController {

    private final WalletService walletService;

    public WalletController(WalletService walletService) {
        this.walletService = walletService;
    }

    @GetMapping("/test")
    @Operation(security = {})
    public String test() {
        return "Wallet Service is working through API Gateway!";
    }

    @PostMapping("/create/{userId}")
    public ResponseEntity<Wallet> createWallet(
            @PathVariable Long userId,
            HttpServletRequest request) {

        assertOwner(userId, request);
        Wallet wallet = walletService.createWallet(userId);
        return ResponseEntity.ok(wallet);
    }

    @GetMapping("/user/{userId}")
    public ResponseEntity<Wallet> getWallet(
            @PathVariable Long userId,
            HttpServletRequest request) {

        assertOwner(userId, request);
        Wallet wallet = walletService.getWalletByUserId(userId);
        return ResponseEntity.ok(wallet);
    }

    @PutMapping("/deposit/{userId}")
    public ResponseEntity<Wallet> deposit(
            @PathVariable Long userId,
            @RequestParam BigDecimal amount,
            HttpServletRequest request) {

        assertOwner(userId, request);
        Wallet wallet = walletService.deposit(userId, amount);
        return ResponseEntity.ok(wallet);
    }

    @PutMapping("/withdraw/{userId}")
    public ResponseEntity<Wallet> withdraw(
            @PathVariable Long userId,
            @RequestParam BigDecimal amount,
            HttpServletRequest request) {

        assertOwner(userId, request);
        Wallet wallet = walletService.withdraw(userId, amount);
        return ResponseEntity.ok(wallet);
    }

    private void assertOwner(Long userId, HttpServletRequest request) {
        Object value = request.getAttribute("authenticatedUserId");
        if (!(value instanceof Long authenticatedUserId)
                || !authenticatedUserId.equals(userId)) {
            throw new ForbiddenException(
                    "You can only access your own wallet"
            );
        }
    }
}
