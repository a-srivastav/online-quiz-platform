package com.quizplatform.service;

import com.quizplatform.dao.UserDao;
import com.quizplatform.model.User;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

/** Authenticates accounts and validates registration data before storing BCrypt hashes. */
@Service
public class AuthService {
    private static final int MAX_NAME_LENGTH = 120;
    private static final int MAX_EMAIL_LENGTH = 190;
    private static final int MIN_PASSWORD_LENGTH = 8;
    private static final int MAX_PASSWORD_BYTES = 72;

    private final UserDao users;
    private final BCryptPasswordEncoder encoder;

    public AuthService(UserDao users, BCryptPasswordEncoder encoder) {
        this.users = users;
        this.encoder = encoder;
    }

    /** Checks credentials with one generic message for invalid addresses and passwords. */
    public User login(String email, String password) {
        if (!isValidEmail(email) || password == null || password.isBlank()
                || password.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
            throw invalidCredentials();
        }

        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        User user = users.findByEmail(normalizedEmail).orElseThrow(AuthService::invalidCredentials);
        if (!encoder.matches(password, user.getPasswordHash())) {
            throw invalidCredentials();
        }
        return user;
    }

    /** Validates account fields, then stores the normalized email and encoded password. */
    public void register(String name, String email, String password, String role) {
        String trimmedName = name == null ? "" : name.trim();
        String normalizedEmail = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);

        if (trimmedName.isEmpty() || trimmedName.codePointCount(0, trimmedName.length()) > MAX_NAME_LENGTH) {
            throw new IllegalArgumentException("Name is required and must be at most 120 characters.");
        }
        if (!isValidEmail(normalizedEmail)) {
            throw new IllegalArgumentException("Enter a valid email address of at most 190 characters.");
        }
        if (password == null || password.isBlank() || password.length() < MIN_PASSWORD_LENGTH) {
            throw new IllegalArgumentException("Password must contain at least 8 characters and must not be blank.");
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
            throw new IllegalArgumentException("Password must be no more than 72 UTF-8 bytes.");
        }
        if (!"CREATOR".equals(role) && !"PARTICIPANT".equals(role)) {
            throw new IllegalArgumentException("Choose a valid account type.");
        }
        if (users.findByEmail(normalizedEmail).isPresent()) {
            throw new IllegalArgumentException("An account already uses that email.");
        }

        users.create(trimmedName, normalizedEmail, encoder.encode(password), role);
    }

    private static boolean isValidEmail(String email) {
        if (email == null || email.isBlank() || email.length() > MAX_EMAIL_LENGTH || email.contains("..")) {
            return false;
        }
        return email.matches("^[A-Za-z0-9+_.-]+@[A-Za-z0-9](?:[A-Za-z0-9.-]*[A-Za-z0-9])?$");
    }

    private static IllegalArgumentException invalidCredentials() {
        return new IllegalArgumentException("Email or password is incorrect.");
    }
}
