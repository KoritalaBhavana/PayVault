package com.payvault.wallet.exception;

public class InternalAuthenticationException extends RuntimeException {

    public InternalAuthenticationException() {
        super("Valid internal service authentication is required");
    }
}
