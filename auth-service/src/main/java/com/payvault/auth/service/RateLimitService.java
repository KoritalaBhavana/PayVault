package com.payvault.auth.service;

import com.payvault.auth.exception.RateLimitException;
import org.springframework.stereotype.Service;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class RateLimitService {

    private static final int LIMIT = 20;
    private static final long WINDOW_MILLIS = 60_000;

    private final ConcurrentHashMap<String, Deque<Long>> hits =
            new ConcurrentHashMap<>();

    public void consume(String key) {
        long now = System.currentTimeMillis();
        Deque<Long> window = hits.computeIfAbsent(key, ignored -> new ArrayDeque<>());

        synchronized (window) {
            while (!window.isEmpty() && now - window.peekFirst() > WINDOW_MILLIS) {
                window.removeFirst();
            }

            if (window.size() >= LIMIT) {
                throw new RateLimitException(
                        "Too many recipient lookups. Please wait a minute and try again."
                );
            }

            window.addLast(now);
        }
    }
}
