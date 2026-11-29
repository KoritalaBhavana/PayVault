package com.payvault.transactionservice.service;

import com.payvault.transactionservice.entity.Transaction;
import com.payvault.transactionservice.entity.TransactionStatus;
import com.payvault.transactionservice.exception.ApiException;
import com.payvault.transactionservice.repository.TransactionRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class TransactionService {

    private static final int CURRENCY_SCALE = 2;
    private static final int MAX_INTEGER_DIGITS = 17;

    private final TransactionRepository transactionRepository;

    public TransactionService(TransactionRepository transactionRepository) {
        this.transactionRepository = transactionRepository;
    }

    public Transaction createTransaction(
            Long senderUserId,
            Long receiverUserId,
            BigDecimal amount,
            String note) {
        validateParticipants(senderUserId, receiverUserId);
        Transaction transaction = newTransaction(
                senderUserId, receiverUserId, normalizeAmount(amount), note, null);
        return transactionRepository.saveAndFlush(transaction);
    }

    public Transaction prepareTransfer(
            String idempotencyKey,
            Long senderUserId,
            Long receiverUserId,
            BigDecimal amount,
            String note) {
        validateIdempotencyKey(idempotencyKey);
        validateParticipants(senderUserId, receiverUserId);
        BigDecimal normalizedAmount = normalizeAmount(amount);

        Optional<Transaction> existing =
                transactionRepository.findByIdempotencyKey(idempotencyKey);
        if (existing.isPresent()) {
            return verifySameRequest(
                    existing.get(), senderUserId, receiverUserId,
                    normalizedAmount, note);
        }

        Transaction transaction = newTransaction(
                senderUserId, receiverUserId, normalizedAmount, note, idempotencyKey);
        try {
            return transactionRepository.saveAndFlush(transaction);
        } catch (DataIntegrityViolationException exception) {
            Transaction concurrent = transactionRepository
                    .findByIdempotencyKey(idempotencyKey)
                    .orElseThrow(() -> exception);
            return verifySameRequest(
                    concurrent, senderUserId, receiverUserId,
                    normalizedAmount, note);
        }
    }

    private Transaction newTransaction(
            Long senderUserId,
            Long receiverUserId,
            BigDecimal amount,
            String note,
            String idempotencyKey) {
        Transaction transaction = new Transaction();
        transaction.setTransactionReference("TXN-" + UUID.randomUUID());
        transaction.setIdempotencyKey(idempotencyKey);
        transaction.setSenderUserId(senderUserId);
        transaction.setReceiverUserId(receiverUserId);
        transaction.setAmount(amount);
        transaction.setNote(note);
        transaction.setStatus(TransactionStatus.PENDING);
        transaction.setCreatedAt(LocalDateTime.now());
        transaction.setUpdatedAt(LocalDateTime.now());
        return transaction;
    }

    private Transaction verifySameRequest(
            Transaction transaction,
            Long senderUserId,
            Long receiverUserId,
            BigDecimal amount,
            String note) {
        if (!transaction.getSenderUserId().equals(senderUserId)
                || !transaction.getReceiverUserId().equals(receiverUserId)
                || transaction.getAmount().compareTo(amount) != 0
                || !java.util.Objects.equals(transaction.getNote(), note)) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "IDEMPOTENCY_CONFLICT",
                    "Idempotency-Key was already used with a different transfer");
        }
        return transaction;
    }

    private void validateParticipants(Long senderUserId, Long receiverUserId) {
        if (senderUserId == null || senderUserId <= 0
                || receiverUserId == null || receiverUserId <= 0) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST, "INVALID_USER_ID",
                    "Sender and receiver IDs must be positive");
        }
        if (senderUserId.equals(receiverUserId)) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST, "SELF_TRANSFER",
                    "Sender and receiver cannot be the same user");
        }
    }

    private BigDecimal normalizeAmount(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST, "INVALID_AMOUNT",
                    "Transaction amount must be greater than zero");
        }
        try {
            BigDecimal normalized = amount.setScale(
                    CURRENCY_SCALE, RoundingMode.UNNECESSARY);
            if (normalized.precision() - normalized.scale() > MAX_INTEGER_DIGITS) {
                throw new ApiException(
                        HttpStatus.BAD_REQUEST, "INVALID_AMOUNT",
                        "Transaction amount exceeds the supported range");
            }
            return normalized;
        } catch (ArithmeticException exception) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST, "INVALID_AMOUNT",
                    "Transaction amount may have at most two decimal places");
        }
    }

    private void validateIdempotencyKey(String key) {
        if (key == null || !key.matches("[A-Za-z0-9._:-]{1,128}")) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST, "INVALID_IDEMPOTENCY_KEY",
                    "Idempotency-Key must contain 1 to 128 URL-safe characters");
        }
    }

    public Transaction getTransactionById(Long id) {
        return transactionRepository.findById(id)
                .orElseThrow(() -> new ApiException(
                        HttpStatus.NOT_FOUND, "TRANSACTION_NOT_FOUND",
                        "Transaction not found"));
    }

    public Transaction getTransactionByReference(String reference) {
        return transactionRepository.findByTransactionReference(reference)
                .orElseThrow(() -> new ApiException(
                        HttpStatus.NOT_FOUND, "TRANSACTION_NOT_FOUND",
                        "Transaction not found"));
    }

    public List<Transaction> getSentTransactions(Long userId) {
        return transactionRepository.findBySenderUserId(userId);
    }

    public List<Transaction> getReceivedTransactions(Long userId) {
        return transactionRepository.findByReceiverUserId(userId);
    }

    public List<Transaction> getTransactionsByStatusAndParticipant(
            TransactionStatus status,
            Long userId) {
        return transactionRepository.findByStatusAndParticipant(status, userId);
    }

    @Transactional
    public Transaction updateStatus(
            Long id,
            TransactionStatus status,
            String errorCode,
            String errorMessage) {
        Transaction transaction = getTransactionById(id);
        transaction.setStatus(status);
        transaction.setLastErrorCode(errorCode);
        transaction.setLastErrorMessage(errorMessage);
        transaction.setUpdatedAt(LocalDateTime.now());
        return transactionRepository.saveAndFlush(transaction);
    }

    @Transactional
    public Transaction updateStatus(Long id, TransactionStatus status) {
        return updateStatus(id, status, null, null);
    }
}
