package com.payvault.gateway;

import java.security.SecureRandom;
import java.util.Base64;

public final class JwtTestSecret {

    private static final String VALUE = create();

    private JwtTestSecret() {
    }

    public static String value() {
        return VALUE;
    }

    private static String create() {
        byte[] key = new byte[64];
        new SecureRandom().nextBytes(key);
        return Base64.getEncoder().encodeToString(key);
    }
}
