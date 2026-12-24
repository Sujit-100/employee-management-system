package com.ems.auth.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

// Limits password guessing. Kept in memory, so a restart clears it.
@Component
public class LoginAttempts {

    // Made-up emails must not fill the memory
    private static final int MAX_EMAILS = 10_000;

    private record Attempts(int count, Instant last) {
    }

    // Oldest entry first
    private final Map<String, Attempts> attempts = new LinkedHashMap<>();

    private final int maxAttempts;
    private final Duration blockDuration;
    private final Clock clock;

    @Autowired
    public LoginAttempts(
            @Value("${auth.login.max-attempts}") int maxAttempts,
            @Value("${auth.login.block-duration}") Duration blockDuration) {
        this(maxAttempts, blockDuration, Clock.systemUTC());
    }

    LoginAttempts(int maxAttempts, Duration blockDuration, Clock clock) {
        this.maxAttempts = maxAttempts;
        this.blockDuration = blockDuration;
        this.clock = clock;
    }

    // Counts the attempt before the password is checked. Otherwise many
    // guesses at the same time could all pass. False means blocked.
    public synchronized boolean tryStart(String email) {

        Instant now = clock.instant();
        Attempts earlier = attempts.get(email);

        if (earlier == null
                || !now.isBefore(earlier.last().plus(blockDuration))) {
            earlier = new Attempts(0, now);
        }

        if (earlier.count() >= maxAttempts) {
            return false;
        }

        // Removed first, so the entry moves to the end
        attempts.remove(email);
        attempts.put(email, new Attempts(earlier.count() + 1, now));

        if (attempts.size() > MAX_EMAILS) {
            attempts.remove(attempts.keySet().iterator().next());
        }

        return true;
    }

    public synchronized void succeeded(String email) {
        attempts.remove(email);
    }
}
