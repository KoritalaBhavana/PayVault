
package com.payvault.transactionservice.repository;

import com.payvault.transactionservice.entity.Transaction;
import com.payvault.transactionservice.entity.TransactionStatus;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface TransactionRepository
        extends JpaRepository<Transaction, Long> {

    Optional<Transaction> findByTransactionReference(
            String transactionReference
    );

    List<Transaction> findBySenderUserId(Long senderUserId);

    List<Transaction> findByReceiverUserId(Long receiverUserId);

    List<Transaction> findByStatus(TransactionStatus status);
}