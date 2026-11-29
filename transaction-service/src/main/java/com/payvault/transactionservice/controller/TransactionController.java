package com.payvault.transactionservice.controller;

import com.payvault.transactionservice.entity.Transaction;
import com.payvault.transactionservice.entity.TransactionStatus;
import com.payvault.transactionservice.exception.ForbiddenException;
import com.payvault.transactionservice.service.TransactionService;
import com.payvault.transactionservice.service.TransferService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;

@RestController
@RequestMapping("/api/transactions")
@SecurityRequirement(name = "bearerAuth")
public class TransactionController {

    private final TransactionService transactionService;
    private final TransferService transferService;

    public TransactionController(
            TransactionService transactionService,
            TransferService transferService) {

        this.transactionService = transactionService;
        this.transferService = transferService;
    }

    @GetMapping("/test")
    @Operation(security = {})
    public String test() {
        return "Transaction Service is working through API Gateway!";
    }

    @PostMapping("/create")
    public ResponseEntity<Transaction> createTransaction(
            @RequestParam Long senderUserId,
            @RequestParam Long receiverUserId,
            @RequestParam BigDecimal amount,
            @RequestParam(required = false) String note,
            HttpServletRequest request) {

        assertSender(senderUserId, request);

        Transaction transaction = transactionService.createTransaction(
                senderUserId,
                receiverUserId,
                amount,
                note
        );

        return ResponseEntity.ok(transaction);
    }

    @PostMapping("/transfer")
    public ResponseEntity<Transaction> transfer(
            @RequestParam Long senderUserId,
            @RequestParam Long receiverUserId,
            @RequestParam BigDecimal amount,
            @RequestParam(required = false) String note,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            HttpServletRequest request) {

        assertSender(senderUserId, request);

        Transaction transaction = transferService.transfer(
                idempotencyKey,
                senderUserId,
                receiverUserId,
                amount,
                note
        );

        return ResponseEntity.ok(transaction);
    }

    @GetMapping("/{id}")
    public ResponseEntity<Transaction> getTransactionById(
            @PathVariable Long id,
            HttpServletRequest request) {

        Transaction transaction = transactionService.getTransactionById(id);
        assertParticipant(transaction, request);
        return ResponseEntity.ok(transaction);
    }

    @GetMapping("/reference/{reference}")
    public ResponseEntity<Transaction> getTransactionByReference(
            @PathVariable String reference,
            HttpServletRequest request) {

        Transaction transaction =
                transactionService.getTransactionByReference(reference);
        assertParticipant(transaction, request);
        return ResponseEntity.ok(transaction);
    }

    @GetMapping("/sent/{userId}")
    public ResponseEntity<List<Transaction>> getSentTransactions(
            @PathVariable Long userId,
            HttpServletRequest request) {

        assertSelf(userId, request);
        return ResponseEntity.ok(transactionService.getSentTransactions(userId));
    }

    @GetMapping("/received/{userId}")
    public ResponseEntity<List<Transaction>> getReceivedTransactions(
            @PathVariable Long userId,
            HttpServletRequest request) {

        assertSelf(userId, request);
        return ResponseEntity.ok(
                transactionService.getReceivedTransactions(userId)
        );
    }

    @GetMapping("/status/{status}")
    public ResponseEntity<List<Transaction>> getTransactionsByStatus(
            @PathVariable TransactionStatus status,
            HttpServletRequest request) {

        List<Transaction> transactions =
                transactionService.getTransactionsByStatusAndParticipant(
                        status, callerId(request));

        return ResponseEntity.ok(transactions);
    }

    @PutMapping("/{id}/status")
    public ResponseEntity<Transaction> updateStatus(
            @PathVariable Long id,
            @RequestParam TransactionStatus status) {
        throw new ForbiddenException(
                "Transaction status is managed by the transfer workflow");
    }

    private void assertSender(Long senderUserId, HttpServletRequest request) {
        if (!callerId(request).equals(senderUserId)) {
            throw new ForbiddenException(
                    "You can only create transfers from your own wallet"
            );
        }
    }

    private void assertSelf(Long userId, HttpServletRequest request) {
        if (!callerId(request).equals(userId)) {
            throw new ForbiddenException(
                    "You can only view your own transactions"
            );
        }
    }

    private void assertParticipant(
            Transaction transaction,
            HttpServletRequest request) {

        Long callerId = callerId(request);
        if (!callerId.equals(transaction.getSenderUserId())
                && !callerId.equals(transaction.getReceiverUserId())) {
            throw new ForbiddenException(
                    "You can only view your own transactions"
            );
        }
    }

    private Long callerId(HttpServletRequest request) {
        Object value = request.getAttribute("authenticatedUserId");
        if (!(value instanceof Long authenticatedUserId)) {
            throw new ForbiddenException("Authentication is required");
        }
        return authenticatedUserId;
    }
}
