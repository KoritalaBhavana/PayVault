package com.payvault.transactionservice.client;

import java.math.BigDecimal;

public record InternalTransferRequest(
        Long senderUserId,
        Long receiverUserId,
        BigDecimal amount) {
}
