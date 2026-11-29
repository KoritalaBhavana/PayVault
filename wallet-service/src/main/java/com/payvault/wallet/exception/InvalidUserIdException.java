package com.payvault.wallet.exception;

public class InvalidUserIdException extends RuntimeException {

    public InvalidUserIdException() {
        super("User ID must be a positive number");
    }
}
