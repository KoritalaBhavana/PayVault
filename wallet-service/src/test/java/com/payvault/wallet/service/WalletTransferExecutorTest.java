package com.payvault.wallet.service;

import com.payvault.wallet.dto.InternalTransferRequest;
import com.payvault.wallet.dto.InternalTransferResponse;
import com.payvault.wallet.entity.Wallet;
import com.payvault.wallet.entity.WalletTransferOperation;
import com.payvault.wallet.exception.InvalidAmountException;
import com.payvault.wallet.repository.WalletRepository;
import com.payvault.wallet.repository.WalletTransferOperationRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WalletTransferExecutorTest {

    @Mock
    private WalletRepository walletRepository;

    @Mock
    private WalletTransferOperationRepository operationRepository;

    @Mock
    private UserStatusService userStatusService;

    @InjectMocks
    private WalletTransferExecutor executor;

    @Test
    void transfersAtomicallyAndLocksInAscendingUserOrder() {
        Wallet first = new Wallet(12L, new BigDecimal("20.00"));
        Wallet second = new Wallet(31L, new BigDecimal("80.00"));
        when(operationRepository.findById("transfer-1")).thenReturn(Optional.empty());
        when(operationRepository.saveAndFlush(any(WalletTransferOperation.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(walletRepository.findByUserIdForUpdate(12L)).thenReturn(Optional.of(first));
        when(walletRepository.findByUserIdForUpdate(31L)).thenReturn(Optional.of(second));
        when(walletRepository.save(any(Wallet.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        InternalTransferResponse result = executor.execute(
                "transfer-1",
                new InternalTransferRequest(31L, 12L, new BigDecimal("15.00")));

        assertThat(result.status()).isEqualTo("COMPLETED");
        assertThat(result.senderBalance()).isEqualByComparingTo("65.00");
        assertThat(result.receiverBalance()).isEqualByComparingTo("35.00");
        InOrder order = inOrder(walletRepository);
        order.verify(walletRepository).findByUserIdForUpdate(12L);
        order.verify(walletRepository).findByUserIdForUpdate(31L);
        verify(walletRepository).save(first);
        verify(walletRepository).save(second);
        verify(userStatusService).assertActive(31L);
        verify(userStatusService).assertActive(12L);
    }

    @Test
    void recordsInsufficientBalanceWithoutChangingEitherWallet() {
        Wallet sender = new Wallet(12L, new BigDecimal("2.00"));
        Wallet receiver = new Wallet(31L, new BigDecimal("8.00"));
        when(operationRepository.findById("transfer-2")).thenReturn(Optional.empty());
        when(operationRepository.saveAndFlush(any(WalletTransferOperation.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(walletRepository.findByUserIdForUpdate(12L)).thenReturn(Optional.of(sender));
        when(walletRepository.findByUserIdForUpdate(31L)).thenReturn(Optional.of(receiver));

        InternalTransferResponse result = executor.execute(
                "transfer-2",
                new InternalTransferRequest(12L, 31L, new BigDecimal("3.00")));

        assertThat(result.status()).isEqualTo("REJECTED");
        assertThat(result.errorCode()).isEqualTo("INSUFFICIENT_BALANCE");
        assertThat(sender.getBalance()).isEqualByComparingTo("2.00");
        assertThat(receiver.getBalance()).isEqualByComparingTo("8.00");
        verify(walletRepository, never()).save(any(Wallet.class));
    }

    @Test
    void rejectsSelfTransfersAndInvalidAmountsBeforeWalletMutation() {
        assertThatThrownBy(() -> executor.execute(
                "transfer-3",
                new InternalTransferRequest(12L, 12L, new BigDecimal("1.00"))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Sender and receiver cannot be the same user");
        assertThatThrownBy(() -> executor.execute(
                "transfer-4",
                new InternalTransferRequest(12L, 31L, BigDecimal.ZERO)))
                .isInstanceOf(InvalidAmountException.class);
        assertThatThrownBy(() -> executor.execute(
                "transfer-5",
                new InternalTransferRequest(12L, 31L, new BigDecimal("1.001"))))
                .isInstanceOf(InvalidAmountException.class);
        verify(walletRepository, never()).save(any(Wallet.class));
    }

    @Test
    void replaysStoredResultAndRejectsSameKeyWithDifferentPayload() {
        WalletTransferOperation operation = new WalletTransferOperation();
        operation.setIdempotencyKey("transfer-6");
        operation.setSenderUserId(12L);
        operation.setReceiverUserId(31L);
        operation.setAmount(new BigDecimal("5.00"));
        operation.setStatus("COMPLETED");
        operation.setSenderBalance(new BigDecimal("15.00"));
        operation.setReceiverBalance(new BigDecimal("25.00"));
        when(operationRepository.findById("transfer-6"))
                .thenReturn(Optional.of(operation));

        InternalTransferResponse replay = executor.execute(
                "transfer-6",
                new InternalTransferRequest(12L, 31L, new BigDecimal("5.00")));
        assertThat(replay.status()).isEqualTo("COMPLETED");
        assertThat(replay.senderBalance()).isEqualByComparingTo("15.00");

        assertThatThrownBy(() -> executor.execute(
                "transfer-6",
                new InternalTransferRequest(12L, 31L, new BigDecimal("6.00"))))
                .isInstanceOf(
                        com.payvault.wallet.exception.IdempotencyConflictException.class);
        verify(walletRepository, never()).findByUserIdForUpdate(any());
    }
}
