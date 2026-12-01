package com.daymate.backend.auth;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class AuthSessionService {

    private final AuthSessionRepository sessionRepository;
    private final SecureTokenService tokenService;
    private final Duration refreshExpiration;
    private final Duration rememberMeRefreshExpiration;

    AuthSessionService(
            AuthSessionRepository sessionRepository,
            SecureTokenService tokenService,
            @Value("${app.auth.refresh-expiration}") Duration refreshExpiration,
            @Value("${app.auth.remember-me-refresh-expiration}") Duration rememberMeRefreshExpiration) {
        if (refreshExpiration.isZero() || refreshExpiration.isNegative()
                || rememberMeRefreshExpiration.isZero() || rememberMeRefreshExpiration.isNegative()) {
            throw new IllegalStateException("Refresh-token expirations must be greater than zero.");
        }
        this.sessionRepository = sessionRepository;
        this.tokenService = tokenService;
        this.refreshExpiration = refreshExpiration;
        this.rememberMeRefreshExpiration = rememberMeRefreshExpiration;
    }

    SessionCredentials create(UUID userId, boolean rememberMe) {
        Instant now = Instant.now();
        Duration duration = rememberMe ? rememberMeRefreshExpiration : refreshExpiration;
        SecureTokenService.GeneratedToken token = tokenService.generate();
        AuthSession session = new AuthSession(
                userId,
                token.hash(),
                rememberMe,
                now,
                now.plus(duration));
        sessionRepository.save(session);
        return new SessionCredentials(session, token.value());
    }

    @Transactional
    SessionCredentials refresh(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            throw new InvalidAuthTokenException();
        }

        AuthSession session = sessionRepository
                .findByRefreshTokenHashForUpdate(tokenService.hash(refreshToken))
                .orElseThrow(InvalidAuthTokenException::new);
        Instant now = Instant.now();
        if (!session.isActiveAt(now)) {
            throw new InvalidAuthTokenException();
        }

        SecureTokenService.GeneratedToken rotatedToken = tokenService.generate();
        session.rotateRefreshToken(rotatedToken.hash(), now);
        return new SessionCredentials(session, rotatedToken.value());
    }

    @Transactional
    void revoke(UUID sessionId) {
        sessionRepository.findById(sessionId).ifPresent(session -> session.revoke(Instant.now()));
    }

    @Transactional
    void revokeAll(UUID userId) {
        sessionRepository.revokeAllForUser(userId, Instant.now());
    }

    record SessionCredentials(AuthSession session, String refreshToken) {

        long expiresInSeconds() {
            return Math.max(0, Duration.between(Instant.now(), session.getExpiresAt()).toSeconds());
        }
    }
}
