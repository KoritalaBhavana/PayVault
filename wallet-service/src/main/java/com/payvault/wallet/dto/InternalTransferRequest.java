package com.payvault.wallet.dto;

import java.math.BigDecimal;

public record InternalTransferRequest(
        Long senderUserId,
        Long receiverUserId,
        BigDecimal amount) {
}
