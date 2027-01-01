package com.artcenter.identity.application;

import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory sliding-window limiter for registration and verification abuse protection.
 */
@Component
public class AttemptRateLimiter {

    private final Map<String, List<Instant>> attempts = new ConcurrentHashMap<>();

    public synchronized boolean tryAcquire(String key, int maxAttempts, Duration window) {
        Instant now = Instant.now();
        Instant cutoff = now.minus(window);
        List<Instant> timestamps = attempts.computeIfAbsent(key, ignored -> new ArrayList<>());
        timestamps.removeIf(timestamp -> timestamp.isBefore(cutoff));
        if (timestamps.size() >= maxAttempts) {
            return false;
        }
        timestamps.add(now);
        return true;
    }

    public synchronized void record(String key) {
        attempts.computeIfAbsent(key, ignored -> new ArrayList<>()).add(Instant.now());
    }

    public synchronized boolean isCoolingDown(String key, Duration cooldown) {
        if (cooldown.isZero() || cooldown.isNegative()) {
            return false;
        }
        List<Instant> timestamps = attempts.get(key);
        if (timestamps == null || timestamps.isEmpty()) {
            return false;
        }
        Instant lastAttempt = timestamps.get(timestamps.size() - 1);
        return lastAttempt.plus(cooldown).isAfter(Instant.now());
    }
}
