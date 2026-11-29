package com.payvault.user;

import java.security.SecureRandom;
import java.util.Base64;

final class JwtTestSecret {

    private static final String VALUE = create();

    private JwtTestSecret() {
    }

    static String value() {
        return VALUE;
    }

    private static String create() {
        byte[] key = new byte[64];
        new SecureRandom().nextBytes(key);
        return Base64.getEncoder().encodeToString(key);
    }
}
