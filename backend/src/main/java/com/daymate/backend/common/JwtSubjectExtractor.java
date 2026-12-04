package com.daymate.backend.common;

import java.util.UUID;

import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Extracts typed user identifiers from authenticated JWT principals.
 */
public final class JwtSubjectExtractor {

    private JwtSubjectExtractor() {
    }

    public static UUID extractUserId(Jwt jwt) {
        if (jwt == null || jwt.getSubject() == null) {
            throw new UnauthorizedException();
        }
        try {
            return UUID.fromString(jwt.getSubject());
        } catch (IllegalArgumentException exception) {
            throw new UnauthorizedException();
        }
    }
}
