package com.daymate.backend.auth;

public interface AuthMailService {

    void sendEmailVerification(String email, String fullName, String token);

    void sendPasswordReset(String email, String fullName, String token);

    void sendPasswordChanged(String email, String fullName);
}
