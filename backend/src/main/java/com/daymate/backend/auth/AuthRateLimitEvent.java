package com.daymate.backend.auth;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "auth_rate_limit_events")
class AuthRateLimitEvent {

    @Id
    private UUID id;

    @Column(name = "scope_hash", nullable = false, length = 64)
    private String scopeHash;

    @Column(name = "attempted_at", nullable = false)
    private Instant attemptedAt;

    protected AuthRateLimitEvent() {
    }

    AuthRateLimitEvent(String scopeHash, Instant attemptedAt) {
        this.id = UUID.randomUUID();
        this.scopeHash = scopeHash;
        this.attemptedAt = attemptedAt;
    }
}
