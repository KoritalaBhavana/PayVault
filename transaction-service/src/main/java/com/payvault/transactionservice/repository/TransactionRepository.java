
package com.payvault.transactionservice.repository;

import com.payvault.transactionservice.entity.Transaction;
import com.payvault.transactionservice.entity.TransactionStatus;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface TransactionRepository
        extends JpaRepository<Transaction, Long> {

    Optional<Transaction> findByTransactionReference(
            String transactionReference
    );

    Optional<Transaction> findByIdempotencyKey(String idempotencyKey);

    List<Transaction> findBySenderUserId(Long senderUserId);

    List<Transaction> findByReceiverUserId(Long receiverUserId);

    List<Transaction> findByStatus(TransactionStatus status);

    @Query("""
            select tx from Transaction tx
            where tx.status = :status
              and (tx.senderUserId = :userId
                   or tx.receiverUserId = :userId)
            order by tx.createdAt desc
            """)
    List<Transaction> findByStatusAndParticipant(
            @Param("status") TransactionStatus status,
            @Param("userId") Long userId);
}