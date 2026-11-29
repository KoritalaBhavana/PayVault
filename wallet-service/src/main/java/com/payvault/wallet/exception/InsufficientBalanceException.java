package com.payvault.wallet.exception;

public class InsufficientBalanceException extends RuntimeException {

    public InsufficientBalanceException() {
        super("Wallet has insufficient funds");
    }
}
