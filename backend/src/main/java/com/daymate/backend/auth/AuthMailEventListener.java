package com.daymate.backend.auth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
class AuthMailEventListener {

    private static final Logger LOGGER = LoggerFactory.getLogger(AuthMailEventListener.class);

    private final AuthMailService mailService;

    AuthMailEventListener(AuthMailService mailService) {
        this.mailService = mailService;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void deliver(AuthMailEvent event) {
        try {
            switch (event.type()) {
                case EMAIL_VERIFICATION -> mailService.sendEmailVerification(
                        event.email(), event.fullName(), event.token());
                case PASSWORD_RESET -> mailService.sendPasswordReset(
                        event.email(), event.fullName(), event.token());
                case PASSWORD_CHANGED -> mailService.sendPasswordChanged(
                        event.email(), event.fullName());
            }
        } catch (RuntimeException exception) {
            // Authentication succeeds even if the provider is temporarily unavailable.
            // The user can safely request another verification or reset message.
            LOGGER.error("Could not deliver authentication email to {}.", event.email(), exception);
        }
    }
}
