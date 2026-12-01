package com.daymate.backend.auth;

import java.time.Instant;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;

public interface AuthRateLimitEventRepository extends JpaRepository<AuthRateLimitEvent, UUID> {

    long countByScopeHashAndAttemptedAtAfter(String scopeHash, Instant cutoff);

    @Modifying
    long deleteByScopeHash(String scopeHash);

    @Modifying
    long deleteByAttemptedAtBefore(Instant cutoff);
}
