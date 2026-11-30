package com.quizplatform.service;

import com.quizplatform.dao.UserDao;
import com.quizplatform.model.Admin;
import com.quizplatform.model.Participant;
import com.quizplatform.model.QuizCreator;
import com.quizplatform.model.User;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Verifies that seeded accounts can authenticate using their shared demo password. */
class AuthServiceTest {
    // BCrypt hash for the seeded demo password used by all sample accounts.
    private static final String SEEDED_HASH = "$2a$10$VQxEIQ465O1pXyZ.lkN7.OE.0mCqrQf9xSWq56fZiKIvP5rTTsu6.";

    @Test
    void seededAccountsAuthenticateWithDemoPassword() {
        // Mock the data-access layer so each test account is returned without a database.
        UserDao users = mock(UserDao.class);
        Map<String, User> accounts = Map.of(
                "admin@quizplatform.local", new Admin(1, "System Administrator", "admin@quizplatform.local", SEEDED_HASH),
                "creator@quizplatform.local", new QuizCreator(2, "Aarav Sharma", "creator@quizplatform.local", SEEDED_HASH),
                "participant@quizplatform.local", new Participant(3, "Ananya Patel", "participant@quizplatform.local", SEEDED_HASH));
        // Configure the mock lookup to return the matching role-specific user for each email.
        accounts.forEach((email, user) -> when(users.findByEmail(email)).thenReturn(Optional.of(user)));

        AuthService auth = new AuthService(users, new BCryptPasswordEncoder());

        // The demo password must authenticate every role and preserve each account's role.
        accounts.forEach((email, expected) -> assertEquals(expected.getRole(), auth.login(email, "password").getRole()));
    }

    @Test
    void registrationRejectsNullBlankAndOverlongFields() {
        UserDao users = mock(UserDao.class);
        AuthService auth = new AuthService(users, new BCryptPasswordEncoder());

        assertThrows(IllegalArgumentException.class, () -> auth.register(null, "a@example.com", "password", "PARTICIPANT"));
        assertThrows(IllegalArgumentException.class, () -> auth.register(" ", "a@example.com", "password", "PARTICIPANT"));
        assertThrows(IllegalArgumentException.class, () -> auth.register("A".repeat(121), "a@example.com", "password", "PARTICIPANT"));
        assertThrows(IllegalArgumentException.class, () -> auth.register("Ada", null, "password", "PARTICIPANT"));
        assertThrows(IllegalArgumentException.class, () -> auth.register("Ada", "bad..email@example.com", "password", "PARTICIPANT"));
        assertThrows(IllegalArgumentException.class, () -> auth.register("Ada", "a".repeat(181) + "@example.com", "password", "PARTICIPANT"));
        verify(users, never()).create(anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void registrationRejectsBlankShortAndOverlongPasswordsAndNullRoles() {
        UserDao users = mock(UserDao.class);
        AuthService auth = new AuthService(users, new BCryptPasswordEncoder());

        assertThrows(IllegalArgumentException.class, () -> auth.register("Ada", "ada@example.com", null, "PARTICIPANT"));
        assertThrows(IllegalArgumentException.class, () -> auth.register("Ada", "ada@example.com", "        ", "PARTICIPANT"));
        assertThrows(IllegalArgumentException.class, () -> auth.register("Ada", "ada@example.com", "short", "PARTICIPANT"));
        assertThrows(IllegalArgumentException.class, () -> auth.register("Ada", "ada@example.com", "é".repeat(37), "PARTICIPANT"));
        assertThrows(IllegalArgumentException.class, () -> auth.register("Ada", "ada@example.com", "password", null));
        verify(users, never()).create(anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void registrationNormalizesEmailAndStoresAHash() {
        UserDao users = mock(UserDao.class);
        when(users.findByEmail("ada@example.com")).thenReturn(Optional.empty());
        AuthService auth = new AuthService(users, new BCryptPasswordEncoder());

        auth.register(" Ada ", "ADA@EXAMPLE.COM", "password", "CREATOR");

        org.mockito.ArgumentCaptor<String> passwordHash = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(users).create(eq("Ada"), eq("ada@example.com"), passwordHash.capture(), eq("CREATOR"));
        assertTrue(new BCryptPasswordEncoder().matches("password", passwordHash.getValue()));
    }

    @Test
    void loginRejectsNullAndMalformedInputsWithGenericMessage() {
        UserDao users = mock(UserDao.class);
        AuthService auth = new AuthService(users, new BCryptPasswordEncoder());

        assertEquals("Email or password is incorrect.", assertThrows(IllegalArgumentException.class, () -> auth.login(null, "password")).getMessage());
        assertEquals("Email or password is incorrect.", assertThrows(IllegalArgumentException.class, () -> auth.login("bad..email@example.com", "password")).getMessage());
        assertEquals("Email or password is incorrect.", assertThrows(IllegalArgumentException.class, () -> auth.login("ada@example.com", null)).getMessage());
        verify(users, never()).findByEmail(anyString());
    }
}
