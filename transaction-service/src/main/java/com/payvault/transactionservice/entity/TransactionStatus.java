
package com.payvault.transactionservice.entity;

public enum TransactionStatus {

    PENDING,
    PROCESSING,
    COMPLETED,
    FAILED,
    RECOVERY_REQUIRED,
    RESOLVED
}