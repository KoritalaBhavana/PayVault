
package com.payvault.transactionservice.controller;

import com.payvault.transactionservice.entity.Transaction;
import com.payvault.transactionservice.entity.TransactionStatus;
import com.payvault.transactionservice.service.TransactionService;
import com.payvault.transactionservice.service.TransferService;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;

@RestController
@RequestMapping("/api/transactions")
public class TransactionController {

    private final TransactionService transactionService;
    private final TransferService transferService;

    public TransactionController(
            TransactionService transactionService,
            TransferService transferService) {

        this.transactionService = transactionService;
        this.transferService = transferService;
    }

    // 1. Test endpoint
    @GetMapping("/test")
    public String test() {

        return "Transaction Service is working through API Gateway!";
    }

    // 2. Create a pending transaction
    @PostMapping("/create")
    public ResponseEntity<Transaction> createTransaction(

            @RequestParam Long senderUserId,

            @RequestParam Long receiverUserId,

            @RequestParam BigDecimal amount,

            @RequestParam(required = false) String note) {

        Transaction transaction = transactionService.createTransaction(
                senderUserId,
                receiverUserId,
                amount,
                note
        );

        return ResponseEntity.ok(transaction);
    }

    // 3. Transfer money between users
    @PostMapping("/transfer")
    public ResponseEntity<Transaction> transfer(

            @RequestParam Long senderUserId,

            @RequestParam Long receiverUserId,

            @RequestParam BigDecimal amount,

            @RequestParam(required = false) String note,

            @RequestHeader("Authorization") String token) {

        Transaction transaction = transferService.transfer(
                senderUserId,
                receiverUserId,
                amount,
                note,
                token
        );

        return ResponseEntity.ok(transaction);
    }

    // 4. Get transaction by ID
    @GetMapping("/{id}")
    public ResponseEntity<Transaction> getTransactionById(

            @PathVariable Long id) {

        Transaction transaction = transactionService.getTransactionById(id);

        return ResponseEntity.ok(transaction);
    }

    // 5. Get transaction by reference
    @GetMapping("/reference/{reference}")
    public ResponseEntity<Transaction> getTransactionByReference(

            @PathVariable String reference) {

        Transaction transaction =
                transactionService.getTransactionByReference(reference);

        return ResponseEntity.ok(transaction);
    }

    // 6. Get sent transactions
    @GetMapping("/sent/{userId}")
    public ResponseEntity<List<Transaction>> getSentTransactions(

            @PathVariable Long userId) {

        List<Transaction> transactions =
                transactionService.getSentTransactions(userId);

        return ResponseEntity.ok(transactions);
    }

    // 7. Get received transactions
    @GetMapping("/received/{userId}")
    public ResponseEntity<List<Transaction>> getReceivedTransactions(

            @PathVariable Long userId) {

        List<Transaction> transactions =
                transactionService.getReceivedTransactions(userId);

        return ResponseEntity.ok(transactions);
    }

    // 8. Get transactions by status
    @GetMapping("/status/{status}")
    public ResponseEntity<List<Transaction>> getTransactionsByStatus(

            @PathVariable TransactionStatus status) {

        List<Transaction> transactions =
                transactionService.getTransactionsByStatus(status);

        return ResponseEntity.ok(transactions);
    }

    // 9. Update transaction status
    @PutMapping("/{id}/status")
    public ResponseEntity<Transaction> updateStatus(

            @PathVariable Long id,

            @RequestParam TransactionStatus status) {

        Transaction transaction =
                transactionService.updateStatus(id, status);

        return ResponseEntity.ok(transaction);
    }
}