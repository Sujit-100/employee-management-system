package com.ems.auth.service;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.*;

class LoginAttemptsTest {

    private static final String EMAIL = "asha@example.com";

    private Instant now = Instant.parse("2027-01-04T10:00:00Z");

    // A clock the test can move
    private final Clock clock = new Clock() {
        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }
    };

    private final LoginAttempts attempts =
            new LoginAttempts(3, Duration.ofMinutes(15), clock);

    @Test
    void shouldBlockOnlyThisEmailUntilTimeIsOver() {

        attempt(3);
        assertFalse(attempts.tryStart(EMAIL));
        assertTrue(attempts.tryStart("ben@example.com"));

        // Trying while blocked does not make the block longer
        now = now.plus(Duration.ofMinutes(14));
        assertFalse(attempts.tryStart(EMAIL));

        now = now.plus(Duration.ofMinutes(1));
        attempt(3);
        assertFalse(attempts.tryStart(EMAIL));
    }

    @Test
    void shouldStartAgainAfterSuccess() {

        attempt(2);
        attempts.succeeded(EMAIL);
        attempt(3);
        assertFalse(attempts.tryStart(EMAIL));
    }

    private void attempt(int times) {
        for (int i = 0; i < times; i++) {
            assertTrue(attempts.tryStart(EMAIL));
        }
    }
}
