package com.payvault.wallet.service;

import com.payvault.wallet.dto.InternalTransferRequest;
import com.payvault.wallet.dto.InternalTransferResponse;
import com.payvault.wallet.entity.Wallet;
import com.payvault.wallet.entity.WalletTransferOperation;
import com.payvault.wallet.exception.InsufficientBalanceException;
import com.payvault.wallet.exception.InvalidAmountException;
import com.payvault.wallet.exception.InvalidUserIdException;
import com.payvault.wallet.exception.WalletNotFoundException;
import com.payvault.wallet.repository.WalletRepository;
import com.payvault.wallet.repository.WalletTransferOperationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Optional;

@Service
public class WalletTransferExecutor {

    private static final int CURRENCY_SCALE = 2;
    private static final int MAX_INTEGER_DIGITS = 17;

    private final WalletRepository walletRepository;
    private final WalletTransferOperationRepository operationRepository;
    private final UserStatusService userStatusService;

    public WalletTransferExecutor(
            WalletRepository walletRepository,
            WalletTransferOperationRepository operationRepository,
            UserStatusService userStatusService) {
        this.walletRepository = walletRepository;
        this.operationRepository = operationRepository;
        this.userStatusService = userStatusService;
    }

    @Transactional
    public InternalTransferResponse execute(
            String idempotencyKey,
            InternalTransferRequest request) {
        validateKey(idempotencyKey);
        validateIds(request);
        BigDecimal amount = validateAmount(request.amount());

        Optional<WalletTransferOperation> existing =
                operationRepository.findById(idempotencyKey);
        if (existing.isPresent()) {
            return replay(existing.get(), request, amount);
        }

        if (request.senderUserId().equals(request.receiverUserId())) {
            throw new IllegalArgumentException(
                    "Sender and receiver cannot be the same user");
        }

        WalletTransferOperation operation = new WalletTransferOperation();
        operation.setIdempotencyKey(idempotencyKey);
        operation.setSenderUserId(request.senderUserId());
        operation.setReceiverUserId(request.receiverUserId());
        operation.setAmount(amount);
        operation.setStatus("PROCESSING");
        operation.setCreatedAt(Instant.now());
        operationRepository.saveAndFlush(operation);

        userStatusService.assertActive(request.senderUserId());
        userStatusService.assertActive(request.receiverUserId());

        Long firstUserId = Math.min(request.senderUserId(), request.receiverUserId());
        Long secondUserId = Math.max(request.senderUserId(), request.receiverUserId());
        Wallet first = findLockedWallet(firstUserId);
        Wallet second = findLockedWallet(secondUserId);
        Wallet sender = first.getUserId().equals(request.senderUserId()) ? first : second;
        Wallet receiver = first.getUserId().equals(request.receiverUserId()) ? first : second;

        if (sender.getBalance().compareTo(amount) < 0) {
            operation.setStatus("REJECTED");
            operation.setErrorCode("INSUFFICIENT_BALANCE");
            operation.setErrorMessage("Wallet has insufficient funds");
            operation.setSenderBalance(sender.getBalance());
            operation.setReceiverBalance(receiver.getBalance());
            operationRepository.saveAndFlush(operation);
            return response(operation);
        }

        sender.setBalance(sender.getBalance().subtract(amount));
        receiver.setBalance(receiver.getBalance().add(amount));
        walletRepository.save(sender);
        walletRepository.save(receiver);
        operation.setStatus("COMPLETED");
        operation.setSenderBalance(sender.getBalance());
        operation.setReceiverBalance(receiver.getBalance());
        operationRepository.saveAndFlush(operation);
        return response(operation);
    }

    private Wallet findLockedWallet(Long userId) {
        return walletRepository.findByUserIdForUpdate(userId)
                .orElseThrow(() -> new WalletNotFoundException(userId));
    }

    private InternalTransferResponse replay(
            WalletTransferOperation operation,
            InternalTransferRequest request,
            BigDecimal amount) {
        if (!operation.getSenderUserId().equals(request.senderUserId())
                || !operation.getReceiverUserId().equals(request.receiverUserId())
                || operation.getAmount().compareTo(amount) != 0) {
            throw new com.payvault.wallet.exception.IdempotencyConflictException();
        }
        return response(operation);
    }

    private InternalTransferResponse response(WalletTransferOperation operation) {
        return new InternalTransferResponse(
                operation.getIdempotencyKey(),
                operation.getSenderUserId(),
                operation.getReceiverUserId(),
                operation.getAmount(),
                operation.getStatus(),
                operation.getSenderBalance(),
                operation.getReceiverBalance(),
                operation.getErrorCode(),
                operation.getErrorMessage());
    }

    private void validateKey(String key) {
        if (key == null || !key.matches("[A-Za-z0-9._:-]{1,128}")) {
            throw new IllegalArgumentException(
                    "Idempotency-Key must contain 1 to 128 URL-safe characters");
        }
    }

    private void validateIds(InternalTransferRequest request) {
        if (request == null || request.senderUserId() == null
                || request.senderUserId() <= 0
                || request.receiverUserId() == null
                || request.receiverUserId() <= 0) {
            throw new InvalidUserIdException();
        }
    }

    private BigDecimal validateAmount(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) {
            throw new InvalidAmountException("Amount must be greater than zero");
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
