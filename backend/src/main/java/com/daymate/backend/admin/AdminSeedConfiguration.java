package com.daymate.backend.admin;

import java.time.Instant;
import java.util.Locale;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.daymate.backend.auth.UserAccount;
import com.daymate.backend.auth.UserAccountRepository;
import com.daymate.backend.auth.UserRole;

@Configuration
public class AdminSeedConfiguration {

    @Bean
    ApplicationRunner seedDefaultAdminRunner(AdminSeeder adminSeeder) {
        return args -> adminSeeder.seedDefaultAdminIfMissing();
    }

    @Service
    public static class AdminSeeder {

        private final UserAccountRepository userRepository;
        private final PasswordEncoder passwordEncoder;
        private final boolean enabled;
        private final String username;
        private final String email;
        private final String password;
        private final String fullName;

        public AdminSeeder(
                UserAccountRepository userRepository,
                PasswordEncoder passwordEncoder,
                @Value("${app.admin.seed.enabled:true}") boolean enabled,
                @Value("${app.admin.seed.username:admin}") String username,
                @Value("${app.admin.seed.email:admin@daymate.local}") String email,
                @Value("${app.admin.seed.password:Admin1234!}") String password,
                @Value("${app.admin.seed.full-name:مدیر سیستم}") String fullName) {
            this.userRepository = userRepository;
            this.passwordEncoder = passwordEncoder;
            this.enabled = enabled;
            this.username = username.trim().toLowerCase(Locale.ROOT);
            this.email = email.trim().toLowerCase(Locale.ROOT);
            this.password = password;
            this.fullName = fullName.trim();
        }

        @Transactional
        public void seedDefaultAdminIfMissing() {
            if (!enabled || password == null || password.isBlank()) {
                return;
            }
            if (userRepository.existsByRole(UserRole.ADMIN)
                    || userRepository.existsByEmail(email)
                    || userRepository.existsByUsername(username)) {
                return;
            }

            UserAccount admin = new UserAccount(
                    fullName.isEmpty() ? "Admin" : fullName,
                    username,
                    email,
                    passwordEncoder.encode(password));
            admin.updateRole(UserRole.ADMIN);
            admin.setEnabled(true);
            admin.markEmailVerified(Instant.now());
            userRepository.save(admin);
        }
    }
}
