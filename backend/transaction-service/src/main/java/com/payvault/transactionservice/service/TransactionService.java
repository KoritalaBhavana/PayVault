
package com.payvault.transactionservice.service;

import com.payvault.transactionservice.entity.Transaction;
import com.payvault.transactionservice.entity.TransactionStatus;
import com.payvault.transactionservice.repository.TransactionRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
public class TransactionService {

    private final TransactionRepository transactionRepository;

    public TransactionService(TransactionRepository transactionRepository) {
        this.transactionRepository = transactionRepository;
    }

    // 1. Create a new transaction
    @Transactional
    public Transaction createTransaction(
            Long senderUserId,
            Long receiverUserId,
            BigDecimal amount,
            String note) {

        // Validate sender and receiver
        if (senderUserId == null || receiverUserId == null) {
            throw new RuntimeException(
                    "Sender and receiver user IDs are required"
            );
        }

        if (senderUserId.equals(receiverUserId)) {
            throw new RuntimeException(
                    "Sender and receiver cannot be the same"
            );
        }

        // Validate amount
        if (amount == null ||
                amount.compareTo(BigDecimal.ZERO) <= 0) {

            throw new RuntimeException(
                    "Transaction amount must be greater than zero"
            );
        }

        // Create transaction object
        Transaction transaction = new Transaction();

        transaction.setTransactionReference(
                "TXN-" + UUID.randomUUID()
        );

        transaction.setSenderUserId(senderUserId);
        transaction.setReceiverUserId(receiverUserId);
        transaction.setAmount(amount);
        transaction.setNote(note);

        // Initial status
        transaction.setStatus(TransactionStatus.PENDING);

        // Creation time
        transaction.setCreatedAt(LocalDateTime.now());

        // Save transaction
        return transactionRepository.save(transaction);
    }

    // 2. Get transaction by ID
    public Transaction getTransactionById(Long id) {

        return transactionRepository.findById(id)
                .orElseThrow(() ->
                        new RuntimeException(
                                "Transaction not found"
                        )
                );
    }

    // 3. Get transaction by reference
    public Transaction getTransactionByReference(
            String reference) {

        return transactionRepository
                .findByTransactionReference(reference)
                .orElseThrow(() ->
                        new RuntimeException(
                                "Transaction not found"
                        )
                );
    }

    // 4. Get transactions sent by a user
    public List<Transaction> getSentTransactions(
            Long userId) {

        return transactionRepository
                .findBySenderUserId(userId);
    }

    // 5. Get transactions received by a user
    public List<Transaction> getReceivedTransactions(
            Long userId) {

        return transactionRepository
                .findByReceiverUserId(userId);
    }

    // 6. Get transactions by status
    public List<Transaction> getTransactionsByStatus(
            TransactionStatus status) {

        return transactionRepository.findByStatus(status);
    }

    // 7. Update transaction status
    @Transactional
    public Transaction updateStatus(
            Long id,
            TransactionStatus status) {

        if (status == null) {
            throw new RuntimeException(
                    "Transaction status is required"
            );
        }

        Transaction transaction = transactionRepository
                .findById(id)
                .orElseThrow(() ->
                        new RuntimeException(
                                "Transaction not found"
                        )
                );

        transaction.setStatus(status);

        return transactionRepository.save(transaction);
    }
}