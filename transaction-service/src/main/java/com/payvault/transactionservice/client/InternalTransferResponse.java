package com.payvault.transactionservice.client;

import java.math.BigDecimal;

public record InternalTransferResponse(
        String idempotencyKey,
        Long senderUserId,
        Long receiverUserId,
        BigDecimal amount,
        String status,
        BigDecimal senderBalance,
        BigDecimal receiverBalance,
        String errorCode,
        String message) {
}
