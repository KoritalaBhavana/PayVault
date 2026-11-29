package com.payvault.auth.service;

import com.payvault.auth.exception.RateLimitException;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RateLimitServiceTest {

    @Test
    void allowsTwentyRequestsPerKeyWithinTheWindow() {
        RateLimitService service = new RateLimitService();
        String key = UUID.randomUUID().toString();

        for (int attempt = 0; attempt < 20; attempt++) {
            service.consume(key);
        }
    }

    @Test
    void rejectsTheTwentyFirstRequestForTheSameKey() {
        RateLimitService service = new RateLimitService();
        String key = UUID.randomUUID().toString();

        for (int attempt = 0; attempt < 20; attempt++) {
            service.consume(key);
        }

        assertThatThrownBy(() -> service.consume(key))
                .isInstanceOf(RateLimitException.class);
    }
}
