package com.quizplatform.model;

import java.time.LocalDateTime;

/** Safe account details for administrative views; intentionally excludes password hashes. */
public final class UserSummary {
    private final long id;
    private final String name;
    private final String email;
    private final String role;
    private final LocalDateTime createdAt;

    public UserSummary(long id, String name, String email, String role, LocalDateTime createdAt) {
        this.id = id;
        this.name = name;
        this.email = email;
        this.role = role;
        this.createdAt = createdAt;
    }

    public long getId() { return id; }
    public String getName() { return name; }
    public String getEmail() { return email; }
    public String getRole() { return role; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
