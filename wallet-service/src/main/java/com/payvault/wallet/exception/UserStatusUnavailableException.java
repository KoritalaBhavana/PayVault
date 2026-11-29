package com.payvault.wallet.exception;

public class UserStatusUnavailableException extends RuntimeException {

    public UserStatusUnavailableException() {
        super("User status validation is temporarily unavailable");
    }
}
