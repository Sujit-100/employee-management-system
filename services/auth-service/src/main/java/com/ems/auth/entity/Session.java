package com.ems.auth.entity;

import jakarta.persistence.*;

import java.time.Instant;

// One login. As long as it exists, new access tokens can be fetched.
@Entity
@Table(name = "sessions")
public class Session {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long userId;

    // Hash of the current refresh token, never the token itself
    @Column(nullable = false, unique = true, length = 64)
    private String tokenHash;

    // The one before, to notice a stolen token that is used again
    @Column(length = 64)
    private String previousTokenHash;

    @Column(nullable = false)
    private Instant expiresAt;

    public Session() {
    }

    public Session(Long userId, String tokenHash, Instant expiresAt) {
        this.userId = userId;
        this.tokenHash = tokenHash;
        this.expiresAt = expiresAt;
    }

    public Long getId() {
        return id;
    }

    public Long getUserId() {
        return userId;
    }

    public String getTokenHash() {
        return tokenHash;
    }

    public String getPreviousTokenHash() {
        return previousTokenHash;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }
}
