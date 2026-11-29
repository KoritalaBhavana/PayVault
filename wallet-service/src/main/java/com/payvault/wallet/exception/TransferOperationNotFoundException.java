package com.payvault.wallet.exception;

public class TransferOperationNotFoundException extends RuntimeException {

    public TransferOperationNotFoundException(String key) {
        super("Transfer operation not found: " + key);
    }
}
