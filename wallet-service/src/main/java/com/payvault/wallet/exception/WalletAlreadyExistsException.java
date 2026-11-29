package com.payvault.wallet.exception;

public class WalletAlreadyExistsException extends RuntimeException {

    public WalletAlreadyExistsException(Long userId) {
        super("A wallet already exists for user " + userId);
    }
}
