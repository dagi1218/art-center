package com.artcenter.identity.application;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory failed-login limiter keyed by normalized email.
 */
@Component
public class LoginAttemptLimiter {

    private final Map<String, List<Instant>> failures = new ConcurrentHashMap<>();
    private final int maxFailures;
    private final Duration window;

    public LoginAttemptLimiter(
            @Value("${artcenter.security.login-max-failures:5}") int maxFailures,
            @Value("${artcenter.security.login-window-minutes:15}") long windowMinutes
    ) {
        this.maxFailures = maxFailures;
        this.window = Duration.ofMinutes(windowMinutes);
    }

    public synchronized boolean isBlocked(String email) {
        return recentFailures(email).size() >= maxFailures;
    }

    public synchronized void recordFailure(String email) {
        recentFailures(email).add(Instant.now());
    }

    public synchronized void reset(String email) {
        failures.remove(email);
    }

    private List<Instant> recentFailures(String email) {
        Instant cutoff = Instant.now().minus(window);
        List<Instant> timestamps = failures.computeIfAbsent(email, ignored -> new ArrayList<>());
        timestamps.removeIf(timestamp -> timestamp.isBefore(cutoff));
        return timestamps;
    }
}
