
package com.payvault.transactionservice.service;

import com.payvault.transactionservice.client.WalletClient;
import com.payvault.transactionservice.entity.Transaction;
import com.payvault.transactionservice.entity.TransactionStatus;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;

@Service
public class TransferService {

    private final TransactionService transactionService;
    private final WalletClient walletClient;

    public TransferService(
            TransactionService transactionService,
            WalletClient walletClient) {

        this.transactionService = transactionService;
        this.walletClient = walletClient;
    }

    public Transaction transfer(
            Long senderUserId,
            Long receiverUserId,
            BigDecimal amount,
            String note,
            String token) {

        // Step 1: Create a pending transaction
        Transaction transaction = transactionService.createTransaction(
                senderUserId,
                receiverUserId,
                amount,
                note
        );

        boolean withdrawalCompleted = false;

        try {

            // Step 2: Withdraw money from sender
            walletClient.withdraw(
                    senderUserId,
                    amount,
                    token
            );

            withdrawalCompleted = true;

            // TEST ONLY:
            // Simulate receiver failure after sender withdrawal
            if ("SIMULATE_RECEIVER_FAILURE".equals(note)) {
                throw new RuntimeException(
                        "Simulated receiver deposit failure"
                );
            }

            // Step 3: Deposit money into receiver
            walletClient.deposit(
                    receiverUserId,
                    amount,
                    token
            );

            // Step 4: Mark transaction as completed
            transaction = transactionService.updateStatus(
                    transaction.getId(),
                    TransactionStatus.COMPLETED
            );

            return transaction;

        } catch (Exception exception) {

            // Step 5: Compensation if withdrawal succeeded
            if (withdrawalCompleted) {

                try {

                    walletClient.deposit(
                            senderUserId,
                            amount,
                            token
                    );

                } catch (Exception compensationException) {

                    // Try to mark the transaction as failed
                    transactionService.updateStatus(
                            transaction.getId(),
                            TransactionStatus.FAILED
                    );

                    throw new RuntimeException(
                            "Transfer failed and compensation also failed: "
                                    + compensationException.getMessage()
                    );
                }
            }

            // Step 6: Mark transaction as failed
            transactionService.updateStatus(
                    transaction.getId(),
                    TransactionStatus.FAILED
            );

            // Step 7: Return the original transfer failure
            throw new RuntimeException(
                    "Transfer failed: " + exception.getMessage()
            );
        }
    }
}