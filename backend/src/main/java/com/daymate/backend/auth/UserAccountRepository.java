package com.daymate.backend.auth;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface UserAccountRepository extends JpaRepository<UserAccount, UUID> {

    Optional<UserAccount> findByEmail(String email);

    Optional<UserAccount> findByUsername(String username);

    boolean existsByEmail(String email);

    boolean existsByUsername(String username);

    boolean existsByRole(UserRole role);

    List<UserAccount> findAllByOrderByCreatedAtDesc();

    long countByRole(UserRole role);

    long countByEnabledTrue();

    long countByCreatedAtAfter(Instant cutoff);
}
