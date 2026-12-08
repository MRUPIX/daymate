package com.daymate.backend.auth;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

public interface AuthActionTokenRepository extends JpaRepository<AuthActionToken, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select token from AuthActionToken token
             where token.tokenHash = :tokenHash
               and token.purpose = :purpose
            """)
    Optional<AuthActionToken> findForUpdate(
            @Param("tokenHash") String tokenHash,
            @Param("purpose") AuthActionToken.Purpose purpose);

    @Modifying
    @Query("""
            update AuthActionToken token
               set token.usedAt = :usedAt
             where token.userId = :userId
               and token.purpose = :purpose
               and token.usedAt is null
            """)
    int invalidateUnused(
            @Param("userId") UUID userId,
            @Param("purpose") AuthActionToken.Purpose purpose,
            @Param("usedAt") Instant usedAt);

    @Modifying
    @Query("""
            delete from AuthActionToken token
             where token.expiresAt < :cutoff
                or (token.usedAt is not null and token.usedAt < :cutoff)
            """)
    int deleteExpiredOrUsedBefore(@Param("cutoff") Instant cutoff);

    void deleteAllByUserId(UUID userId);
}
