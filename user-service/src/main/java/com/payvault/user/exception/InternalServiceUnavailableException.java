package com.payvault.user.exception;

public class InternalServiceUnavailableException extends RuntimeException {

    public InternalServiceUnavailableException() {
        super("Internal service authentication is not configured");
    }
}
