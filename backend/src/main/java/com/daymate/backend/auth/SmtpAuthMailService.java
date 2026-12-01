package com.daymate.backend.auth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.web.util.UriComponentsBuilder;

@Service
class SmtpAuthMailService implements AuthMailService {

    private static final Logger LOGGER = LoggerFactory.getLogger(SmtpAuthMailService.class);

    private final JavaMailSender mailSender;
    private final boolean enabled;
    private final String from;
    private final String verificationUrl;
    private final String passwordResetUrl;

    SmtpAuthMailService(
            JavaMailSender mailSender,
            @Value("${app.auth.mail.enabled}") boolean enabled,
            @Value("${app.auth.mail.from}") String from,
            @Value("${app.auth.mail.verification-url}") String verificationUrl,
            @Value("${app.auth.mail.password-reset-url}") String passwordResetUrl) {
        this.mailSender = mailSender;
        this.enabled = enabled;
        this.from = from;
        this.verificationUrl = verificationUrl;
        this.passwordResetUrl = passwordResetUrl;
    }

    @Override
    public void sendEmailVerification(String email, String fullName, String token) {
        String link = linkWithToken(verificationUrl, token);
        send(
                email,
                "Verify your Daymate email",
                "Hello " + fullName + ",\n\nVerify your email by opening this link:\n"
                        + link + "\n\nThis link expires in 24 hours.");
    }

    @Override
    public void sendPasswordReset(String email, String fullName, String token) {
        String link = linkWithToken(passwordResetUrl, token);
        send(
                email,
                "Reset your Daymate password",
                "Hello " + fullName + ",\n\nReset your password by opening this link:\n"
                        + link + "\n\nThis link expires in 30 minutes. "
                        + "If you did not request this, you can ignore this email.");
    }

    @Override
    public void sendPasswordChanged(String email, String fullName) {
        send(
                email,
                "Your Daymate password was changed",
                "Hello " + fullName + ",\n\nYour Daymate password was changed. "
                        + "If this was not you, contact support immediately.");
    }

    private String linkWithToken(String baseUrl, String token) {
        return UriComponentsBuilder.fromUriString(baseUrl)
                .queryParam("token", token)
                .build()
                .encode()
                .toUriString();
    }

    private void send(String recipient, String subject, String body) {
        if (!enabled) {
            LOGGER.warn("Authentication email delivery is disabled; message to {} was not sent.", recipient);
            return;
        }

        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(recipient);
        message.setSubject(subject);
        message.setText(body);
        mailSender.send(message);
    }
}
