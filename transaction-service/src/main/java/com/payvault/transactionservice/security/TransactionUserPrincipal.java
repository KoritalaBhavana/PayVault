package com.payvault.transactionservice.security;

public record TransactionUserPrincipal(Long userId, String subject) {
}
