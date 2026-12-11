package com.daymate.backend.auth;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

import org.hibernate.exception.ConstraintViolationException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private static final int BCRYPT_MAX_PASSWORD_BYTES = 72;
    private static final Pattern USERNAME_PATTERN = Pattern.compile("[\\p{L}\\p{M}\\p{N}_.-]+");

    private final UserAccountRepository userRepository;
    private final AuthActionTokenRepository actionTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuthSessionService sessionService;
    private final SecureTokenService tokenService;
    private final ApplicationEventPublisher eventPublisher;
    private final Duration emailVerificationExpiration;
    private final Duration passwordResetExpiration;
    private final String dummyPasswordHash;

    public AuthService(
            UserAccountRepository userRepository,
            AuthActionTokenRepository actionTokenRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            AuthSessionService sessionService,
            SecureTokenService tokenService,
            ApplicationEventPublisher eventPublisher,
            @Value("${app.auth.email-verification-expiration}") Duration emailVerificationExpiration,
            @Value("${app.auth.password-reset-expiration}") Duration passwordResetExpiration) {
        if (emailVerificationExpiration.isZero() || emailVerificationExpiration.isNegative()
                || passwordResetExpiration.isZero() || passwordResetExpiration.isNegative()) {
            throw new IllegalStateException("Authentication action-token expirations must be positive.");
        }
        this.userRepository = userRepository;
        this.actionTokenRepository = actionTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.sessionService = sessionService;
        this.tokenService = tokenService;
        this.eventPublisher = eventPublisher;
        this.emailVerificationExpiration = emailVerificationExpiration;
        this.passwordResetExpiration = passwordResetExpiration;
        this.dummyPasswordHash = passwordEncoder.encode("daymate-invalid-password-placeholder");
    }

    @Transactional
    AuthResult signup(String username, String email, String password, boolean rememberMe) {
        String displayName = username.trim();
        String normalizedUsername = normalizeUsername(displayName);
        String normalizedEmail = normalizeEmail(email);
        validatePassword(password);

        if (userRepository.existsByEmail(normalizedEmail)) {
            throw new EmailAlreadyInUseException();
        }
        if (userRepository.existsByUsername(normalizedUsername)) {
            throw new UsernameAlreadyInUseException();
        }

        UserAccount user = new UserAccount(
                displayName,
                normalizedUsername,
                normalizedEmail,
                passwordEncoder.encode(password));

        try {
            user = userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException exception) {
            if (exception.getCause() instanceof ConstraintViolationException violation
                    && ("23505".equals(violation.getSQLState()) || "23000".equals(violation.getSQLState()))) {
                String constraint = violation.getConstraintName();
                String message = violation.getMessage();
                if ((constraint != null && constraint.toLowerCase(Locale.ROOT).contains("uk_app_users_username"))
                        || (message != null && message.toLowerCase(Locale.ROOT).contains("uk_app_users_username"))) {
                    throw new UsernameAlreadyInUseException();
                }
                throw new EmailAlreadyInUseException();
            }
            throw exception;
        }

        issueActionToken(user, AuthActionToken.Purpose.EMAIL_VERIFICATION);
        return authenticate(user, rememberMe);
    }

    @Transactional(readOnly = true)
    String resolveLoginEmail(String identifier) {
        String normalized = normalizeEmail(identifier);
        if (normalized.contains("@")) {
            return normalized;
        }
        return userRepository.findByUsername(normalized).map(UserAccount::getEmail).orElse(null);
    }

    @Transactional
    AuthResult login(String email, String password, boolean rememberMe) {
        if (password.getBytes(StandardCharsets.UTF_8).length > BCRYPT_MAX_PASSWORD_BYTES) {
            throw new InvalidCredentialsException();
        }
        UserAccount user = email == null ? null : userRepository.findByEmail(email).orElse(null);

        if (user == null) {
            passwordEncoder.matches(password, dummyPasswordHash);
            throw new InvalidCredentialsException();
        }
        if (!passwordEncoder.matches(password, user.getPasswordHash())) {
            throw new InvalidCredentialsException();
        }
        if (!user.isEnabled()) {
            throw new AccountDisabledException();
        }

        return authenticate(user, rememberMe);
    }

    @Transactional
    AuthResult refresh(String refreshToken) {
        AuthSessionService.SessionCredentials credentials = sessionService.refresh(refreshToken);
        UserAccount user = userRepository.findById(credentials.session().getUserId())
                .orElseThrow(InvalidAuthTokenException::new);
        if (!user.isEnabled()) {
            throw new InvalidAuthTokenException();
        }
        return issue(user, credentials);
    }

    @Transactional
    AuthResult verifyEmail(String rawToken, boolean rememberMe) {
        AuthActionToken token = consumeActionToken(rawToken, AuthActionToken.Purpose.EMAIL_VERIFICATION);
        UserAccount user = userRepository.findById(token.getUserId())
                .orElseThrow(InvalidAuthTokenException::new);
        user.verifyEmail(Instant.now());
        return authenticate(user, rememberMe);
    }

    @Transactional
    void requestEmailVerification(String email) {
        userRepository.findByEmail(normalizeEmail(email))
                .filter(user -> !user.isEmailVerified())
                .ifPresent(user -> issueActionToken(user, AuthActionToken.Purpose.EMAIL_VERIFICATION));
    }

    @Transactional
    void requestPasswordReset(String email) {
        userRepository.findByEmail(normalizeEmail(email))
                .ifPresent(user -> issueActionToken(user, AuthActionToken.Purpose.PASSWORD_RESET));
    }

    @Transactional
    AuthResult resetPassword(String rawToken, String newPassword, boolean rememberMe) {
        validatePassword(newPassword);
        AuthActionToken token = consumeActionToken(rawToken, AuthActionToken.Purpose.PASSWORD_RESET);
        UserAccount user = userRepository.findById(token.getUserId())
                .orElseThrow(InvalidAuthTokenException::new);

        if (passwordEncoder.matches(newPassword, user.getPasswordHash())) {
            throw new AuthValidationException("password", "The new password must be different.");
        }

        user.changePassword(passwordEncoder.encode(newPassword), Instant.now());
        sessionService.revokeAll(user.getId());
        eventPublisher.publishEvent(new AuthMailEvent(
                AuthMailEvent.Type.PASSWORD_CHANGED,
                user.getEmail(),
                user.getFullName(),
                null));
        return authenticate(user, rememberMe);
    }

    @Transactional
    AuthResult changePassword(
            String subject,
            String currentPassword,
            String newPassword,
            boolean rememberMe) {
        validatePassword(newPassword);
        UserAccount user = currentUser(subject);
        if (!passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
            throw new InvalidCredentialsException();
        }
        if (passwordEncoder.matches(newPassword, user.getPasswordHash())) {
            throw new AuthValidationException("newPassword", "The new password must be different.");
        }

        user.changePassword(passwordEncoder.encode(newPassword), Instant.now());
        sessionService.revokeAll(user.getId());
        eventPublisher.publishEvent(new AuthMailEvent(
                AuthMailEvent.Type.PASSWORD_CHANGED,
                user.getEmail(),
                user.getFullName(),
                null));
        return authenticate(user, rememberMe);
    }

    @Transactional
    void logout(String sessionId) {
        sessionService.revoke(parseUuid(sessionId));
    }

    @Transactional
    void logoutAll(String subject) {
        sessionService.revokeAll(parseUuid(subject));
    }

    @Transactional(readOnly = true)
    UserAccount currentUser(String subject) {
        UUID userId = parseUuid(subject);
        return userRepository.findById(userId).orElseThrow(InvalidCredentialsException::new);
    }

    @Transactional
    UserAccount updateTheme(String subject, String rawTheme) {
        String normalizedTheme = rawTheme == null ? "" : rawTheme.trim().toLowerCase(Locale.ROOT);
        if (!"classic".equals(normalizedTheme) && !"icpc".equals(normalizedTheme)) {
            throw new AuthValidationException("theme", "Theme must be classic or icpc.");
        }
        UserAccount user = currentUser(subject);
        user.updateTheme(normalizedTheme);
        return userRepository.saveAndFlush(user);
    }

    private AuthResult authenticate(UserAccount user, boolean rememberMe) {
        return issue(user, sessionService.create(user.getId(), rememberMe));
    }

    private AuthResult issue(UserAccount user, AuthSessionService.SessionCredentials credentials) {
        JwtService.IssuedToken accessToken = jwtService.issue(user, credentials.session());
        return new AuthResult(
                user,
                accessToken.value(),
                accessToken.expiresInSeconds(),
                credentials.refreshToken(),
                credentials.expiresInSeconds(),
                credentials.session().isRememberMe());
    }

    private void issueActionToken(UserAccount user, AuthActionToken.Purpose purpose) {
        Instant now = Instant.now();
        actionTokenRepository.invalidateUnused(user.getId(), purpose, now);
        SecureTokenService.GeneratedToken generatedToken = tokenService.generate();
        Duration expiration = purpose == AuthActionToken.Purpose.EMAIL_VERIFICATION
                ? emailVerificationExpiration
                : passwordResetExpiration;
        actionTokenRepository.save(new AuthActionToken(
                user.getId(),
                purpose,
                generatedToken.hash(),
                now,
                now.plus(expiration)));

        AuthMailEvent.Type mailType = purpose == AuthActionToken.Purpose.EMAIL_VERIFICATION
                ? AuthMailEvent.Type.EMAIL_VERIFICATION
                : AuthMailEvent.Type.PASSWORD_RESET;
        eventPublisher.publishEvent(new AuthMailEvent(
                mailType,
                user.getEmail(),
                user.getFullName(),
                generatedToken.value()));
    }

    private AuthActionToken consumeActionToken(String rawToken, AuthActionToken.Purpose purpose) {
        if (rawToken == null || rawToken.isBlank()) {
            throw new InvalidAuthTokenException();
        }
        AuthActionToken token = actionTokenRepository
                .findForUpdate(tokenService.hash(rawToken), purpose)
                .orElseThrow(InvalidAuthTokenException::new);
        Instant now = Instant.now();
        if (!token.isUsableAt(now)) {
            throw new InvalidAuthTokenException();
        }
        token.use(now);
        return token;
    }

    private String normalizeUsername(String username) {
        String normalized = username.toLowerCase(Locale.ROOT);
        if (username.length() < 2 || normalized.length() > 100
                || !USERNAME_PATTERN.matcher(normalized).matches()) {
            throw new AuthValidationException(
                    "username",
                    "Username must be 2 to 100 characters and contain only letters, numbers, dots, underscores or hyphens.");
        }
        return normalized;
    }

    private String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }

    private void validatePassword(String password) {
        if (password == null || password.length() < 8) {
            throw new AuthValidationException("password", "Password must contain at least 8 characters.");
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > BCRYPT_MAX_PASSWORD_BYTES) {
            throw new AuthValidationException(
                    "password",
                    "Password must not exceed 72 UTF-8 bytes.");
        }
    }

    private UUID parseUuid(String value) {
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException | NullPointerException exception) {
            throw new InvalidCredentialsException();
        }
    }

    record AuthResult(
            UserAccount user,
            String accessToken,
            long expiresInSeconds,
            String refreshToken,
            long refreshExpiresInSeconds,
            boolean rememberMe) {
    }
}
