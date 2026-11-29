package com.payvault.wallet.exception;

public class UserDeactivatedException extends RuntimeException {

    public UserDeactivatedException(Long userId) {
        super("Deactivated user " + userId + " cannot perform wallet operations");
    }
}
