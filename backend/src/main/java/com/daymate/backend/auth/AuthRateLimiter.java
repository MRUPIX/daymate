package com.daymate.backend.auth;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthRateLimiter {

    private final AuthRateLimitEventRepository eventRepository;
    private final SecureTokenService tokenService;
    private final int loginMaxFailures;
    private final Duration loginWindow;
    private final int publicMaxRequests;
    private final Duration publicWindow;

    AuthRateLimiter(
            AuthRateLimitEventRepository eventRepository,
            SecureTokenService tokenService,
            @Value("${app.auth.rate-limit.login-max-failures}") int loginMaxFailures,
            @Value("${app.auth.rate-limit.login-window}") Duration loginWindow,
            @Value("${app.auth.rate-limit.public-max-requests}") int publicMaxRequests,
            @Value("${app.auth.rate-limit.public-window}") Duration publicWindow) {
        if (loginMaxFailures < 1 || publicMaxRequests < 1
                || loginWindow.isNegative() || loginWindow.isZero()
                || publicWindow.isNegative() || publicWindow.isZero()) {
            throw new IllegalStateException("Authentication rate-limit settings must be positive.");
        }
        this.eventRepository = eventRepository;
        this.tokenService = tokenService;
        this.loginMaxFailures = loginMaxFailures;
        this.loginWindow = loginWindow;
        this.publicMaxRequests = publicMaxRequests;
        this.publicWindow = publicWindow;
    }

    @Transactional(readOnly = true)
    public void checkLogin(String clientAddress, String accountKey) {
        assertAllowed(loginScope("ip", clientAddress), loginMaxFailures * 4, loginWindow);
        assertAllowed(loginScope("account", normalize(accountKey)), loginMaxFailures, loginWindow);
    }

    @Transactional
    public void recordLoginFailure(String clientAddress, String accountKey) {
        Instant now = Instant.now();
        eventRepository.save(new AuthRateLimitEvent(loginScope("ip", clientAddress), now));
        eventRepository.save(new AuthRateLimitEvent(loginScope("account", normalize(accountKey)), now));
    }

    @Transactional
    public void recordLoginSuccess(String accountKey) {
        eventRepository.deleteByScopeHash(loginScope("account", normalize(accountKey)));
    }

    @Transactional
    public void consumePublicRequest(String action, String clientAddress, String identifier) {
        consume(publicScope(action, "ip", clientAddress), publicMaxRequests, publicWindow);
        if (identifier != null && !identifier.isBlank()) {
            consume(publicScope(action, "identifier", normalize(identifier)), publicMaxRequests, publicWindow);
        }
    }

    private void consume(String scopeHash, int maximum, Duration window) {
        assertAllowed(scopeHash, maximum, window);
        eventRepository.save(new AuthRateLimitEvent(scopeHash, Instant.now()));
    }

    private void assertAllowed(String scopeHash, int maximum, Duration window) {
        Instant cutoff = Instant.now().minus(window);
        long attempts = eventRepository.countByScopeHashAndAttemptedAtAfter(scopeHash, cutoff);
        if (attempts >= maximum) {
            throw new RateLimitExceededException(window.toSeconds());
        }
    }

    private String loginScope(String type, String value) {
        return tokenService.hash("login\u0000" + type + "\u0000" + value);
    }

    private String publicScope(String action, String type, String value) {
        return tokenService.hash(action + "\u0000" + type + "\u0000" + value);
    }

    private String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }
}
