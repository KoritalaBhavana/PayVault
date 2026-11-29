package com.payvault.transactionservice;

import com.payvault.transactionservice.client.InternalTransferRequest;
import com.payvault.transactionservice.client.InternalTransferResponse;
import com.payvault.transactionservice.client.WalletClient;
import com.payvault.transactionservice.entity.Transaction;
import com.payvault.transactionservice.entity.TransactionStatus;
import com.payvault.transactionservice.exception.ApiException;
import com.payvault.transactionservice.service.TransactionService;
import com.payvault.transactionservice.service.TransferService;
import feign.FeignException;
import feign.Request;
import feign.Response;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataAccessResourceFailureException;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TransferServiceTest {

    private static final String KEY = "transfer-test-1";
    private static final String TOKEN = "internal-test";

    @Mock
    private TransactionService transactionService;

    @Mock
    private WalletClient walletClient;

    private TransferService transferService;
    private Transaction transaction;

    @BeforeEach
    void setUp() {
        transferService = new TransferService(
                transactionService, walletClient, TOKEN);
        transaction = new Transaction();
        transaction.setId(17L);
        transaction.setTransactionReference("TXN-test-17");
        transaction.setIdempotencyKey(KEY);
        transaction.setSenderUserId(11L);
        transaction.setReceiverUserId(12L);
        transaction.setAmount(new BigDecimal("10.00"));
        transaction.setStatus(TransactionStatus.PENDING);
    }

    @Test
    void sendsOneAtomicWalletRequestAndPersistsCompletedState() {
        when(transactionService.prepareTransfer(
                KEY, 11L, 12L, new BigDecimal("10.00"), "memo"))
                .thenReturn(transaction);
        when(walletClient.getTransferResult(KEY, TOKEN))
                .thenThrow(walletException(404));
        when(walletClient.transfer(
                eq(TOKEN), eq(KEY), any(InternalTransferRequest.class)))
                .thenReturn(result("COMPLETED", null));
        when(transactionService.updateStatus(
                17L, TransactionStatus.PROCESSING, null, null))
                .thenReturn(transaction);
        when(transactionService.updateStatus(
                17L, TransactionStatus.COMPLETED, null, null))
                .thenAnswer(invocation -> {
                    transaction.setStatus(TransactionStatus.COMPLETED);
                    return transaction;
                });

        Transaction completed = transferService.transfer(
                KEY, 11L, 12L, new BigDecimal("10.00"), "memo");

        assertThat(completed.getStatus()).isEqualTo(TransactionStatus.COMPLETED);
        verify(walletClient).transfer(eq(TOKEN), eq(KEY), any());
        verify(transactionService).updateStatus(
                17L, TransactionStatus.COMPLETED, null, null);
    }

    @Test
    void recoversLostWalletResponseByQueryingTheDurableResult() {
        when(transactionService.prepareTransfer(
                KEY, 11L, 12L, new BigDecimal("10.00"), null))
                .thenReturn(transaction);
        when(walletClient.getTransferResult(KEY, TOKEN))
                .thenThrow(walletException(404))
                .thenReturn(result("COMPLETED", null));
        when(transactionService.updateStatus(
                17L, TransactionStatus.PROCESSING, null, null))
                .thenReturn(transaction);
        when(transactionService.updateStatus(
                17L, TransactionStatus.COMPLETED, null, null))
                .thenAnswer(invocation -> {
                    transaction.setStatus(TransactionStatus.COMPLETED);
                    return transaction;
                });
        when(walletClient.transfer(
                eq(TOKEN), eq(KEY), any(InternalTransferRequest.class)))
                .thenThrow(walletException(503));

        Transaction recovered = transferService.transfer(
                KEY, 11L, 12L, new BigDecimal("10.00"), null);

        assertThat(recovered.getStatus()).isEqualTo(TransactionStatus.COMPLETED);
        verify(walletClient).transfer(eq(TOKEN), eq(KEY), any());
        verify(walletClient, org.mockito.Mockito.times(2))
                .getTransferResult(KEY, TOKEN);
    }

    @Test
    void leavesUncertainTransfersRecoverableInsteadOfMarkingThemFailed() {
        when(transactionService.prepareTransfer(
                KEY, 11L, 12L, new BigDecimal("10.00"), null))
                .thenReturn(transaction);
        when(walletClient.getTransferResult(KEY, TOKEN))
                .thenThrow(walletException(404));
        when(walletClient.transfer(
                eq(TOKEN), eq(KEY), any(InternalTransferRequest.class)))
                .thenThrow(walletException(503));
        when(transactionService.updateStatus(
                17L, TransactionStatus.PROCESSING, null, null))
                .thenReturn(transaction);
        when(transactionService.updateStatus(
                17L,
                TransactionStatus.RECOVERY_REQUIRED,
                "RECONCILIATION_REQUIRED",
                "Transfer outcome requires reconciliation"))
                .thenReturn(transaction);

        assertThatThrownBy(() -> transferService.transfer(
                KEY, 11L, 12L, new BigDecimal("10.00"), null))
                .isInstanceOf(ApiException.class)
                .extracting("status")
                .isEqualTo(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE);

        verify(transactionService, never()).updateStatus(
                17L, TransactionStatus.FAILED, null, null);
        verify(transactionService).updateStatus(
                17L, TransactionStatus.RECOVERY_REQUIRED,
                "RECONCILIATION_REQUIRED",
                "Transfer outcome requires reconciliation");
    }

    @Test
    void retriesRecoveryRequiredTransferWithSameKeyWithoutCreatingAnotherTransaction() {
        transaction.setStatus(TransactionStatus.RECOVERY_REQUIRED);
        when(transactionService.prepareTransfer(
                KEY, 11L, 12L, new BigDecimal("10.00"), null))
                .thenReturn(transaction);
        when(walletClient.getTransferResult(KEY, TOKEN))
                .thenThrow(walletException(404));
        when(walletClient.transfer(
                eq(TOKEN), eq(KEY), any(InternalTransferRequest.class)))
                .thenReturn(result("COMPLETED", null));
        when(transactionService.updateStatus(
                17L, TransactionStatus.PROCESSING, null, null))
                .thenReturn(transaction);
        when(transactionService.updateStatus(
                17L, TransactionStatus.COMPLETED, null, null))
                .thenAnswer(invocation -> {
                    transaction.setStatus(TransactionStatus.COMPLETED);
                    return transaction;
                });

        Transaction recovered = transferService.transfer(
                KEY, 11L, 12L, new BigDecimal("10.00"), null);

        assertThat(recovered.getId()).isEqualTo(17L);
        assertThat(recovered.getStatus()).isEqualTo(TransactionStatus.COMPLETED);
        verify(transactionService).prepareTransfer(
                KEY, 11L, 12L, new BigDecimal("10.00"), null);
        verify(walletClient).transfer(eq(TOKEN), eq(KEY), any());
    }

    @Test
    void doesNotReportFailureWhenWalletSucceededButTransactionPersistenceFails() {
        when(transactionService.prepareTransfer(
                KEY, 11L, 12L, new BigDecimal("10.00"), null))
                .thenReturn(transaction);
        when(walletClient.getTransferResult(KEY, TOKEN))
                .thenThrow(walletException(404));
        when(walletClient.transfer(
                eq(TOKEN), eq(KEY), any(InternalTransferRequest.class)))
                .thenReturn(result("COMPLETED", null));
        when(transactionService.updateStatus(
                17L, TransactionStatus.PROCESSING, null, null))
                .thenReturn(transaction);
        when(transactionService.updateStatus(
                17L, TransactionStatus.COMPLETED, null, null))
                .thenThrow(new DataAccessResourceFailureException("database unavailable"));
        when(transactionService.updateStatus(
                17L,
                TransactionStatus.RECOVERY_REQUIRED,
                "RECONCILIATION_REQUIRED",
                "Transfer outcome requires reconciliation"))
                .thenThrow(new DataAccessResourceFailureException("database unavailable"));

        assertThatThrownBy(() -> transferService.transfer(
                KEY, 11L, 12L, new BigDecimal("10.00"), null))
                .isInstanceOf(ApiException.class)
                .extracting("status")
                .isEqualTo(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE);

        verify(transactionService, never()).updateStatus(
                17L, TransactionStatus.FAILED, null, null);
    }

    private InternalTransferResponse result(String status, String errorCode) {
        return new InternalTransferResponse(
                KEY, 11L, 12L, new BigDecimal("10.00"), status,
                new BigDecimal("90.00"), new BigDecimal("10.00"),
                errorCode, null);
    }

    private FeignException walletException(int status) {
        Request request = Request.create(
                Request.HttpMethod.GET,
                "http://wallet-service/api/wallet/internal/transfers/" + KEY,
                Map.of(),
                null,
                StandardCharsets.UTF_8,
                null);
        Response response = Response.builder()
                .status(status)
                .reason("test response")
                .request(request)
                .headers(Map.<String, Collection<String>>of())
                .build();
        return FeignException.errorStatus("WalletClient#getTransferResult", response);
    }
}
