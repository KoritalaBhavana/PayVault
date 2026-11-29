package com.payvault.wallet.service;

import java.math.BigDecimal;
import java.math.RoundingMode;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.payvault.wallet.entity.Wallet;
import com.payvault.wallet.exception.InsufficientBalanceException;
import com.payvault.wallet.exception.InvalidAmountException;
import com.payvault.wallet.exception.InvalidUserIdException;
import com.payvault.wallet.exception.WalletAlreadyExistsException;
import com.payvault.wallet.exception.WalletNotFoundException;
import com.payvault.wallet.repository.WalletRepository;

@Service
public class WalletService {

    private static final int CURRENCY_SCALE = 2;
    private static final int MAX_INTEGER_DIGITS = 17;

    private final WalletRepository walletRepository;
    private final UserStatusService userStatusService;

    public WalletService(
            WalletRepository walletRepository,
            UserStatusService userStatusService) {
        this.walletRepository = walletRepository;
        this.userStatusService = userStatusService;
    }

    @Transactional
    public Wallet createWallet(Long userId) {
        validateUserId(userId);
        userStatusService.assertActive(userId);
        if (walletRepository.findByUserId(userId).isPresent()) {
            throw new WalletAlreadyExistsException(userId);
        }

        return walletRepository.saveAndFlush(
                new Wallet(userId, BigDecimal.ZERO.setScale(CURRENCY_SCALE))
        );
    }

    @Transactional(readOnly = true)
    public Wallet getWalletByUserId(Long userId) {
        validateUserId(userId);
        return walletRepository.findByUserId(userId)
                .orElseThrow(() -> new WalletNotFoundException(userId));
    }

    @Transactional
    public Wallet deposit(Long userId, BigDecimal amount) {
        validateUserId(userId);
        BigDecimal normalizedAmount = validateAmount(amount);
        userStatusService.assertActive(userId);
        Wallet wallet = findLockedWallet(userId);
        wallet.setBalance(wallet.getBalance().add(normalizedAmount));
        return walletRepository.saveAndFlush(wallet);
    }

    @Transactional
    public Wallet withdraw(Long userId, BigDecimal amount) {
        validateUserId(userId);
        BigDecimal normalizedAmount = validateAmount(amount);
        userStatusService.assertActive(userId);
        Wallet wallet = findLockedWallet(userId);

        if (wallet.getBalance().compareTo(normalizedAmount) < 0) {
            throw new InsufficientBalanceException();
        }

        wallet.setBalance(wallet.getBalance().subtract(normalizedAmount));
        return walletRepository.saveAndFlush(wallet);
    }

    private Wallet findLockedWallet(Long userId) {
        return walletRepository.findByUserIdForUpdate(userId)
                .orElseThrow(() -> new WalletNotFoundException(userId));
    }

    private void validateUserId(Long userId) {
        if (userId == null || userId <= 0) {
            throw new InvalidUserIdException();
        }
    }

    private BigDecimal validateAmount(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) {
            throw new InvalidAmountException(
                    "Amount must be greater than zero");
        }

        try {
            BigDecimal normalized = amount.setScale(
                    CURRENCY_SCALE, RoundingMode.UNNECESSARY);
            if (normalized.precision() - normalized.scale() > MAX_INTEGER_DIGITS) {
                throw new InvalidAmountException("Amount exceeds the supported range");
            }
            return normalized;
        } catch (ArithmeticException exception) {
            throw new InvalidAmountException(
                    "Amount may have at most two decimal places");
        }
    }
}
