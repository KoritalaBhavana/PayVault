package com.payvault.wallet.service;

import com.payvault.wallet.entity.Wallet;
import com.payvault.wallet.exception.InsufficientBalanceException;
import com.payvault.wallet.exception.InvalidAmountException;
import com.payvault.wallet.exception.InvalidUserIdException;
import com.payvault.wallet.exception.WalletAlreadyExistsException;
import com.payvault.wallet.exception.WalletNotFoundException;
import com.payvault.wallet.repository.WalletRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WalletServiceTest {

    @Mock
    private WalletRepository walletRepository;

    @Mock
    private UserStatusService userStatusService;

    @InjectMocks
    private WalletService walletService;

    @Test
    void createsWalletWithZeroBalance() {
        when(walletRepository.findByUserId(21L)).thenReturn(Optional.empty());
        when(walletRepository.saveAndFlush(any(Wallet.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        Wallet wallet = walletService.createWallet(21L);

        assertThat(wallet.getUserId()).isEqualTo(21L);
        assertThat(wallet.getBalance()).isEqualByComparingTo("0.00");
        verify(walletRepository).saveAndFlush(any(Wallet.class));
        verify(userStatusService).assertActive(21L);
    }

    @Test
    void rejectsDuplicateWallet() {
        when(walletRepository.findByUserId(21L))
                .thenReturn(Optional.of(new Wallet(21L, new BigDecimal("5.00"))));

        assertThatThrownBy(() -> walletService.createWallet(21L))
                .isInstanceOf(WalletAlreadyExistsException.class);
    }

    @Test
    void returnsExistingWalletAndReportsMissingWallet() {
        Wallet existing = new Wallet(21L, new BigDecimal("5.00"));
        when(walletRepository.findByUserId(21L)).thenReturn(Optional.of(existing));
        when(walletRepository.findByUserId(22L)).thenReturn(Optional.empty());

        assertThat(walletService.getWalletByUserId(21L)).isSameAs(existing);
        assertThatThrownBy(() -> walletService.getWalletByUserId(22L))
                .isInstanceOf(WalletNotFoundException.class);
    }

    @Test
    void depositsAndWithdrawsUsingLockedWallet() {
        Wallet wallet = new Wallet(21L, new BigDecimal("10.00"));
        when(walletRepository.findByUserIdForUpdate(21L))
                .thenReturn(Optional.of(wallet));
        when(walletRepository.saveAndFlush(any(Wallet.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        Wallet afterDeposit = walletService.deposit(21L, new BigDecimal("5.25"));
        BigDecimal balanceAfterDeposit = afterDeposit.getBalance();
        Wallet afterWithdrawal = walletService.withdraw(21L, new BigDecimal("3.00"));

        assertThat(balanceAfterDeposit).isEqualByComparingTo("15.25");
        assertThat(afterWithdrawal.getBalance()).isEqualByComparingTo("12.25");
        verify(walletRepository, org.mockito.Mockito.times(2))
                .findByUserIdForUpdate(21L);
        verify(userStatusService, org.mockito.Mockito.times(2)).assertActive(21L);
    }

    @Test
    void rejectsInsufficientBalanceAndInvalidAmounts() {
        when(walletRepository.findByUserIdForUpdate(21L))
                .thenReturn(Optional.of(new Wallet(21L, new BigDecimal("2.00"))));

        assertThatThrownBy(() -> walletService.withdraw(21L, new BigDecimal("3.00")))
                .isInstanceOf(InsufficientBalanceException.class);
        assertThatThrownBy(() -> walletService.deposit(21L, BigDecimal.ZERO))
                .isInstanceOf(InvalidAmountException.class);
        assertThatThrownBy(() -> walletService.deposit(21L, new BigDecimal("1.001")))
                .isInstanceOf(InvalidAmountException.class);
        assertThatThrownBy(() -> walletService.deposit(0L, BigDecimal.ONE))
                .isInstanceOf(InvalidUserIdException.class);
    }
}
