package com.daymate.backend.auth;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

public interface AuthSessionRepository extends JpaRepository<AuthSession, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select session from AuthSession session where session.refreshTokenHash = :tokenHash")
    Optional<AuthSession> findByRefreshTokenHashForUpdate(@Param("tokenHash") String tokenHash);

    @Modifying
    @Query("""
            update AuthSession session
               set session.revokedAt = :revokedAt
             where session.userId = :userId
               and session.revokedAt is null
            """)
    int revokeAllForUser(@Param("userId") UUID userId, @Param("revokedAt") Instant revokedAt);

    long deleteByExpiresAtBefore(Instant cutoff);

    List<AuthSession> findAllByOrderByLastUsedAtDesc();

    long countByRevokedAtIsNullAndExpiresAtAfter(Instant now);

    void deleteAllByUserId(UUID userId);
}
