package com.daymate.backend.auth;

import java.time.Instant;
import java.util.Arrays;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonAlias;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final AuthRateLimiter rateLimiter;
    private final String refreshCookieName;
    private final boolean refreshCookieSecure;
    private final String refreshCookieSameSite;

    public AuthController(
            AuthService authService,
            AuthRateLimiter rateLimiter,
            @Value("${app.auth.refresh-cookie-name}") String refreshCookieName,
            @Value("${app.auth.refresh-cookie-secure}") boolean refreshCookieSecure,
            @Value("${app.auth.refresh-cookie-same-site}") String refreshCookieSameSite) {
        this.authService = authService;
        this.rateLimiter = rateLimiter;
        this.refreshCookieName = refreshCookieName;
        this.refreshCookieSecure = refreshCookieSecure;
        this.refreshCookieSameSite = refreshCookieSameSite;
    }

    @PostMapping("/signup")
    ResponseEntity<AuthResponse> signup(
            @Valid @RequestBody SignupRequest request,
            HttpServletRequest servletRequest,
            HttpServletResponse servletResponse) {
        rateLimiter.consumePublicRequest(
                "signup", clientAddress(servletRequest), request.email());
        AuthService.AuthResult result = authService.signup(
                request.username(),
                request.email(),
                request.password(),
                Boolean.TRUE.equals(request.rememberMe()));
        setRefreshCookie(servletResponse, result);
        return ResponseEntity.status(HttpStatus.CREATED).body(toAuthResponse(result));
    }

    @PostMapping("/login")
    ResponseEntity<AuthResponse> login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest servletRequest,
            HttpServletResponse servletResponse) {
        String clientAddress = clientAddress(servletRequest);
        String email = authService.resolveLoginEmail(request.identifier());
        // Both ways of signing into an account share the same failure limit.
        String accountKey = email == null ? request.identifier() : email;
        rateLimiter.checkLogin(clientAddress, accountKey);

        AuthService.AuthResult result;
        try {
            result = authService.login(
                    email,
                    request.password(),
                    Boolean.TRUE.equals(request.rememberMe()));
        } catch (InvalidCredentialsException exception) {
            rateLimiter.recordLoginFailure(clientAddress, accountKey);
            throw exception;
        }

        rateLimiter.recordLoginSuccess(accountKey);
        setRefreshCookie(servletResponse, result);
        return ResponseEntity.ok(toAuthResponse(result));
    }

    @PostMapping("/refresh")
    ResponseEntity<AuthResponse> refresh(
            @CookieValue(name = "daymate_refresh", required = false) String defaultCookie,
            HttpServletRequest servletRequest,
            HttpServletResponse servletResponse) {
        String refreshToken = configuredCookieValue(servletRequest, defaultCookie);
        if (refreshToken == null || refreshToken.isBlank()) {
            throw new InvalidAuthTokenException();
        }
        rateLimiter.consumePublicRequest("refresh", clientAddress(servletRequest), null);
        AuthService.AuthResult result = authService.refresh(refreshToken);
        setRefreshCookie(servletResponse, result);
        return ResponseEntity.ok(toAuthResponse(result));
    }

    @PostMapping("/logout")
    ResponseEntity<Void> logout(
            @AuthenticationPrincipal Jwt jwt,
            HttpServletResponse servletResponse) {
        authService.logout(jwt.getClaimAsString("sid"));
        clearRefreshCookie(servletResponse);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/logout-all")
    ResponseEntity<Void> logoutAll(
            @AuthenticationPrincipal Jwt jwt,
            HttpServletResponse servletResponse) {
        authService.logoutAll(jwt.getSubject());
        clearRefreshCookie(servletResponse);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/me")
    UserResponse currentUser(@AuthenticationPrincipal Jwt jwt) {
        return toUserResponse(authService.currentUser(jwt.getSubject()));
    }

    @PatchMapping("/preferences")
    UserResponse updatePreferences(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody UpdatePreferencesRequest request) {
        return toUserResponse(authService.updateTheme(jwt.getSubject(), request.theme()));
    }

    @PostMapping("/verify-email")
    ResponseEntity<AuthResponse> verifyEmail(
            @Valid @RequestBody TokenRequest request,
            HttpServletRequest servletRequest,
            HttpServletResponse servletResponse) {
        rateLimiter.consumePublicRequest(
                "verify-email", clientAddress(servletRequest), request.token());
        AuthService.AuthResult result = authService.verifyEmail(
                request.token(), Boolean.TRUE.equals(request.rememberMe()));
        setRefreshCookie(servletResponse, result);
        return ResponseEntity.ok(toAuthResponse(result));
    }

    @GetMapping("/verify-email")
    ResponseEntity<AuthResponse> verifyEmailLink(
            @RequestParam @NotBlank @Size(max = 512) String token,
            HttpServletRequest servletRequest,
            HttpServletResponse servletResponse) {
        rateLimiter.consumePublicRequest(
                "verify-email", clientAddress(servletRequest), token);
        AuthService.AuthResult result = authService.verifyEmail(token, false);
        setRefreshCookie(servletResponse, result);
        return ResponseEntity.ok(toAuthResponse(result));
    }

    @PostMapping("/resend-verification")
    ResponseEntity<MessageResponse> resendVerification(
            @Valid @RequestBody EmailRequest request,
            HttpServletRequest servletRequest) {
        rateLimiter.consumePublicRequest(
                "resend-verification", clientAddress(servletRequest), request.email());
        authService.requestEmailVerification(request.email());
        return ResponseEntity.accepted().body(new MessageResponse(
                "If the account exists and is not verified, a verification email will be sent."));
    }

    @PostMapping("/forgot-password")
    ResponseEntity<MessageResponse> forgotPassword(
            @Valid @RequestBody EmailRequest request,
            HttpServletRequest servletRequest) {
        rateLimiter.consumePublicRequest(
                "forgot-password", clientAddress(servletRequest), request.email());
        authService.requestPasswordReset(request.email());
        return ResponseEntity.accepted().body(new MessageResponse(
                "If the account exists, password-reset instructions will be sent."));
    }

    @PostMapping("/reset-password")
    ResponseEntity<AuthResponse> resetPassword(
            @Valid @RequestBody ResetPasswordRequest request,
            HttpServletRequest servletRequest,
            HttpServletResponse servletResponse) {
        rateLimiter.consumePublicRequest(
                "reset-password", clientAddress(servletRequest), request.token());
        AuthService.AuthResult result = authService.resetPassword(
                request.token(),
                request.password(),
                Boolean.TRUE.equals(request.rememberMe()));
        setRefreshCookie(servletResponse, result);
        return ResponseEntity.ok(toAuthResponse(result));
    }

    @PostMapping("/change-password")
    ResponseEntity<AuthResponse> changePassword(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody ChangePasswordRequest request,
            HttpServletResponse servletResponse) {
        AuthService.AuthResult result = authService.changePassword(
                jwt.getSubject(),
                request.currentPassword(),
                request.newPassword(),
                Boolean.TRUE.equals(request.rememberMe()));
        setRefreshCookie(servletResponse, result);
        return ResponseEntity.ok(toAuthResponse(result));
    }

    private AuthResponse toAuthResponse(AuthService.AuthResult result) {
        return new AuthResponse(
                result.accessToken(),
                "Bearer",
                result.expiresInSeconds(),
                toUserResponse(result.user()));
    }

    private UserResponse toUserResponse(UserAccount user) {
        return new UserResponse(
                user.getId(),
                user.getFullName(),
                user.getUsername(),
                user.getEmail(),
                user.getRole().name(),
                user.isEnabled(),
                user.getTheme(),
                user.getCreatedAt(),
                user.isEmailVerified());
    }

    private void setRefreshCookie(HttpServletResponse response, AuthService.AuthResult result) {
        ResponseCookie.ResponseCookieBuilder cookie = ResponseCookie
                .from(refreshCookieName, result.refreshToken())
                .httpOnly(true)
                .secure(refreshCookieSecure)
                .sameSite(refreshCookieSameSite)
                .path("/api/auth");
        if (result.rememberMe()) {
            cookie.maxAge(result.refreshExpiresInSeconds());
        }
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.build().toString());
    }

    private void clearRefreshCookie(HttpServletResponse response) {
        ResponseCookie cookie = ResponseCookie.from(refreshCookieName, "")
                .httpOnly(true)
                .secure(refreshCookieSecure)
                .sameSite(refreshCookieSameSite)
                .path("/api/auth")
                .maxAge(0)
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    private String configuredCookieValue(HttpServletRequest request, String defaultCookie) {
        if ("daymate_refresh".equals(refreshCookieName)) {
            return defaultCookie;
        }
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        return Arrays.stream(cookies)
                .filter(cookie -> refreshCookieName.equals(cookie.getName()))
                .map(Cookie::getValue)
                .findFirst()
                .orElse(null);
    }

    private String clientAddress(HttpServletRequest request) {
        // Deliberately do not trust X-Forwarded-For unless the deployment configures
        // a trusted forwarded-header filter at the platform boundary.
        return request.getRemoteAddr() == null ? "unknown" : request.getRemoteAddr();
    }

    record SignupRequest(
            @NotBlank(message = "Username is required.")
            @Size(max = 100, message = "Username is too long.")
            String username,

            @NotBlank(message = "Email is required.")
            @Email(message = "Email must be valid.")
            @Size(max = 320, message = "Email is too long.")
            String email,

            @NotBlank(message = "Password is required.")
            @Size(min = 8, max = 72, message = "Password must be between 8 and 72 characters.")
            String password,

            Boolean rememberMe) {
    }

    record LoginRequest(
            @JsonAlias("email")
            @NotBlank(message = "Email or username is required.")
            @Size(max = 320, message = "Email or username is too long.")
            String identifier,

            @NotBlank(message = "Password is required.")
            @Size(max = 72, message = "Password is too long.")
            String password,

            Boolean rememberMe) {
    }

    record TokenRequest(
            @NotBlank(message = "Token is required.")
            @Size(max = 512, message = "Token is too long.")
            String token,

            Boolean rememberMe) {
    }

    record EmailRequest(
            @NotBlank(message = "Email is required.")
            @Email(message = "Email must be valid.")
            @Size(max = 320, message = "Email is too long.")
            String email) {
    }

    record ResetPasswordRequest(
            @NotBlank(message = "Token is required.")
            @Size(max = 512, message = "Token is too long.")
            String token,

            @NotBlank(message = "Password is required.")
            @Size(min = 8, max = 72, message = "Password must be between 8 and 72 characters.")
            String password,

            Boolean rememberMe) {
    }

    record ChangePasswordRequest(
            @NotBlank(message = "Current password is required.")
            @Size(max = 72, message = "Current password is too long.")
            String currentPassword,

            @NotBlank(message = "New password is required.")
            @Size(min = 8, max = 72, message = "New password must be between 8 and 72 characters.")
            String newPassword,

            Boolean rememberMe) {
    }

    record UpdatePreferencesRequest(
            @NotBlank(message = "Theme is required.")
            @Size(max = 20, message = "Theme must not exceed 20 characters.")
            String theme) {
    }

    record AuthResponse(
            String accessToken,
            String tokenType,
            long expiresIn,
            UserResponse user) {
    }

    record UserResponse(
            UUID id,
            String fullName,
            String username,
            String email,
            String role,
            boolean enabled,
            String theme,
            Instant createdAt,
            boolean emailVerified) {
    }

    record MessageResponse(String message) {
    }
}
