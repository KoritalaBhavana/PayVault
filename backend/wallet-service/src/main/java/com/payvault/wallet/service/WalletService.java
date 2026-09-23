
package com.payvault.wallet.service;

import com.payvault.wallet.entity.Wallet;
import com.payvault.wallet.repository.WalletRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

@Service
public class WalletService {

    private final WalletRepository walletRepository;

    public WalletService(WalletRepository walletRepository) {
        this.walletRepository = walletRepository;
    }

    // Create a new wallet
    public Wallet createWallet(Long userId) {

        if (walletRepository.findByUserId(userId).isPresent()) {
            throw new RuntimeException(
                    "Wallet already exists for this user"
            );
        }

        Wallet wallet = new Wallet(
                userId,
                BigDecimal.ZERO
        );

        return walletRepository.save(wallet);
    }

    // Get wallet by user ID
    public Wallet getWalletByUserId(Long userId) {

        return walletRepository.findByUserId(userId)
                .orElseThrow(() ->
                        new RuntimeException(
                                "Wallet not found for this user"
                        )
                );
    }

    // Deposit money into wallet
    @Transactional
    public Wallet deposit(Long userId, BigDecimal amount) {

        if (amount == null ||
                amount.compareTo(BigDecimal.ZERO) <= 0) {

            throw new RuntimeException(
                    "Deposit amount must be greater than zero"
            );
        }

        Wallet wallet = getWalletByUserId(userId);

        BigDecimal newBalance =
                wallet.getBalance().add(amount);

        wallet.setBalance(newBalance);

        return walletRepository.save(wallet);
    }

    // Withdraw money from wallet
    @Transactional
    public Wallet withdraw(Long userId, BigDecimal amount) {

        if (amount == null ||
                amount.compareTo(BigDecimal.ZERO) <= 0) {

            throw new RuntimeException(
                    "Withdrawal amount must be greater than zero"
            );
        }

        Wallet wallet = getWalletByUserId(userId);

        if (wallet.getBalance().compareTo(amount) < 0) {

            throw new RuntimeException(
                    "Insufficient wallet balance"
            );
        }

        BigDecimal newBalance =
                wallet.getBalance().subtract(amount);

        wallet.setBalance(newBalance);

        return walletRepository.save(wallet);
    }
}