package com.daymate.backend.auth;

import java.time.Instant;
import java.util.UUID;

import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

@Component
public class ActiveSessionJwtValidator implements OAuth2TokenValidator<Jwt> {

    private static final OAuth2Error INVALID_SESSION = new OAuth2Error(
            "invalid_token",
            "The authentication session is no longer active.",
            null);

    private final AuthSessionRepository sessionRepository;

    public ActiveSessionJwtValidator(AuthSessionRepository sessionRepository) {
        this.sessionRepository = sessionRepository;
    }

    @Override
    public OAuth2TokenValidatorResult validate(Jwt jwt) {
        try {
            UUID sessionId = UUID.fromString(jwt.getClaimAsString("sid"));
            UUID subject = UUID.fromString(jwt.getSubject());
            return sessionRepository.findById(sessionId)
                    .filter(session -> session.getUserId().equals(subject))
                    .filter(session -> session.isActiveAt(Instant.now()))
                    .map(session -> OAuth2TokenValidatorResult.success())
                    .orElseGet(() -> OAuth2TokenValidatorResult.failure(INVALID_SESSION));
        } catch (IllegalArgumentException | NullPointerException exception) {
            return OAuth2TokenValidatorResult.failure(INVALID_SESSION);
        }
    }
}
