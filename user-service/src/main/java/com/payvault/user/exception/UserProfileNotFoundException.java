package com.payvault.user.exception;

public class UserProfileNotFoundException extends RuntimeException {

    public UserProfileNotFoundException(Long userId) {
        super("User profile " + userId + " was not found");
    }
}
