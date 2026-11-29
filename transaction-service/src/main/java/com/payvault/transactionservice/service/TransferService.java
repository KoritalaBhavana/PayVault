package com.payvault.transactionservice.service;

import com.payvault.transactionservice.client.InternalTransferRequest;
import com.payvault.transactionservice.client.InternalTransferResponse;
import com.payvault.transactionservice.client.WalletClient;
import com.payvault.transactionservice.entity.Transaction;
import com.payvault.transactionservice.entity.TransactionStatus;
import com.payvault.transactionservice.exception.ApiException;
import feign.FeignException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.Optional;

@Service
public class TransferService {

    private static final Logger LOGGER =
            LoggerFactory.getLogger(TransferService.class);

    private final TransactionService transactionService;
    private final WalletClient walletClient;
    private final String internalToken;

    public TransferService(
            TransactionService transactionService,
            WalletClient walletClient,
            @Value("${payvault.internal.token}") String internalToken) {
        this.transactionService = transactionService;
        this.walletClient = walletClient;
        this.internalToken = internalToken;
    }

    public Transaction transfer(
            String idempotencyKey,
            Long senderUserId,
            Long receiverUserId,
            BigDecimal amount,
            String note) {

        Transaction transaction = transactionService.prepareTransfer(
                idempotencyKey, senderUserId, receiverUserId, amount, note);

        if (transaction.getStatus() == TransactionStatus.COMPLETED) {
            return transaction;
        }
        if (transaction.getStatus() == TransactionStatus.FAILED) {
            throw rejected(transaction.getLastErrorCode(),
                    transaction.getLastErrorMessage());
        }

        InternalTransferRequest request = new InternalTransferRequest(
                senderUserId, receiverUserId, transaction.getAmount());

        Optional<InternalTransferResponse> previousResult =
                queryWalletResult(idempotencyKey);
        if (previousResult.isPresent()) {
            return applyWalletResult(transaction, previousResult.get());
        }

        setStatus(transaction, TransactionStatus.PROCESSING, null, null);
        FeignException firstFailure;
        try {
            InternalTransferResponse result = walletClient.transfer(
                    internalToken, idempotencyKey, request);
            return applyWalletResult(transaction, result);
        } catch (FeignException exception) {
            logWalletFailure(transaction, "transfer request", exception);
            firstFailure = exception;
        }

        Optional<InternalTransferResponse> afterFirstFailure =
                queryWalletResult(idempotencyKey);
        if (afterFirstFailure.isPresent()) {
            return applyWalletResult(transaction, afterFirstFailure.get());
        }
        if (isDefinitiveRejection(firstFailure)) {
            failDefinitively(transaction, firstFailure);
        }

        try {
            InternalTransferResponse retried = walletClient.transfer(
                    internalToken, idempotencyKey, request);
            return applyWalletResult(transaction, retried);
        } catch (FeignException retryFailure) {
            logWalletFailure(transaction, "transfer retry", retryFailure);
            Optional<InternalTransferResponse> verifiedResult =
                    queryWalletResult(idempotencyKey);
            if (verifiedResult.isPresent()) {
                return applyWalletResult(transaction, verifiedResult.get());
            }
            markRecoveryRequired(transaction, retryFailure);
            throw unavailable(
                    "Transfer outcome is being reconciled. Retry with the same Idempotency-Key.");
        }
    }

    private Optional<InternalTransferResponse> queryWalletResult(String key) {
        try {
            return Optional.ofNullable(
                    walletClient.getTransferResult(key, internalToken));
        } catch (FeignException.NotFound exception) {
            return Optional.empty();
        } catch (FeignException exception) {
            LOGGER.warn(
                    "Wallet operation lookup failed with HTTP status {}",
                    exception.status());
            return Optional.empty();
        }
    }

    private Transaction applyWalletResult(
            Transaction transaction,
            InternalTransferResponse result) {
        if (result == null
                || !transaction.getIdempotencyKey().equals(result.idempotencyKey())
                || !transaction.getSenderUserId().equals(result.senderUserId())
                || !transaction.getReceiverUserId().equals(result.receiverUserId())
                || transaction.getAmount().compareTo(result.amount()) != 0) {
            markRecoveryRequired(transaction, null);
            throw unavailable(
                    "Wallet returned an operation result that does not match this transaction.");
        }

        if ("COMPLETED".equals(result.status())) {
            return setStatus(
                    transaction, TransactionStatus.COMPLETED, null, null);
        }
        if ("REJECTED".equals(result.status())) {
            Transaction failed = setStatus(
                    transaction,
                    TransactionStatus.FAILED,
                    result.errorCode(),
                    result.message());
            throw rejected(failed.getLastErrorCode(), failed.getLastErrorMessage());
        }

        markRecoveryRequired(transaction, null);
        throw unavailable("Wallet transfer result is not final.");
    }

    private void failDefinitively(
            Transaction transaction,
            FeignException exception) {
        String code = "WALLET_REJECTED_" + exception.status();
        String message = switch (exception.status()) {
            case 400 -> "Wallet rejected the transfer request";
            case 403 -> "Sender or receiver is not active";
            case 404 -> "Sender, receiver, or wallet was not found";
            default -> "Wallet rejected the transfer request";
        };
        Transaction failed = setStatus(
                transaction, TransactionStatus.FAILED, code, message);
        throw rejected(failed.getLastErrorCode(), failed.getLastErrorMessage(),
                exception.status());
    }

    private boolean isDefinitiveRejection(FeignException exception) {
        return exception.status() == 400
                || exception.status() == 403
                || exception.status() == 404;
    }

    private ApiException rejected(String code, String message) {
        HttpStatus status = statusForFailureCode(code);
        return new ApiException(
                status,
                code == null ? "TRANSFER_REJECTED" : code,
                message == null ? "Wallet rejected the transfer" : message);
    }

    private HttpStatus statusForFailureCode(String code) {
        if ("INSUFFICIENT_BALANCE".equals(code)) {
            return HttpStatus.CONFLICT;
        }
        if ("USER_DEACTIVATED".equals(code)) {
            return HttpStatus.FORBIDDEN;
        }
        if ("USER_NOT_FOUND".equals(code) || "WALLET_NOT_FOUND".equals(code)) {
            return HttpStatus.NOT_FOUND;
        }
        if (code != null && code.startsWith("WALLET_REJECTED_")) {
            try {
                HttpStatus status = HttpStatus.resolve(
                        Integer.parseInt(code.substring("WALLET_REJECTED_".length())));
                if (status != null) {
                    return status;
                }
            } catch (NumberFormatException ignored) {
                return HttpStatus.CONFLICT;
            }
        }
        return HttpStatus.CONFLICT;
    }

    private ApiException rejected(
            String code,
            String message,
            int walletStatus) {
        HttpStatus status = switch (walletStatus) {
            case 400 -> HttpStatus.BAD_REQUEST;
            case 403 -> HttpStatus.FORBIDDEN;
            case 404 -> HttpStatus.NOT_FOUND;
            default -> HttpStatus.CONFLICT;
        };
        return new ApiException(
                status,
                code,
                message);
    }

    private Transaction setStatus(
            Transaction transaction,
            TransactionStatus status,
            String errorCode,
            String errorMessage) {
        try {
            return transactionService.updateStatus(
                    transaction.getId(), status, errorCode, errorMessage);
        } catch (DataAccessException exception) {
            markRecoveryRequired(transaction, exception);
            throw unavailable(
                    "Wallet transfer result is durable, but Transaction Service could not persist its status. Retry with the same Idempotency-Key.");
        }
    }

    private void markRecoveryRequired(
            Transaction transaction,
            Exception cause) {
        try {
            transactionService.updateStatus(
                    transaction.getId(),
                    TransactionStatus.RECOVERY_REQUIRED,
                    "RECONCILIATION_REQUIRED",
                    "Transfer outcome requires reconciliation");
        } catch (DataAccessException exception) {
            if (cause != null) {
                exception.addSuppressed(cause);
            }
            LOGGER.error(
                    "Could not persist recovery state for transaction {}",
                    transaction.getTransactionReference(),
                    exception);
        }
    }

    private void logWalletFailure(
            Transaction transaction,
            String operation,
            FeignException exception) {
        LOGGER.warn(
                "Wallet {} failed for transaction {} with HTTP status {}",
                operation,
                transaction.getTransactionReference(),
                exception.status());
    }

    private ApiException unavailable(String message) {
        return new ApiException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "TRANSFER_RECONCILIATION_REQUIRED",
                message);
    }
}
