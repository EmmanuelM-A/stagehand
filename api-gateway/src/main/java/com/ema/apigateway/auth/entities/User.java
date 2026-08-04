package com.ema.apigateway.auth.entities;


import com.ema.apigateway.auth.entities.domain.UserRole;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Getter
@Table(name = "users")
public class User {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Setter
    private String email;

    @Column(name = "password_hash", nullable = false)
    @Setter
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Setter
    private UserRole role;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    @Setter
    private Instant updatedAt;

    protected User() {}

    @Override
    public String toString() {
        return "User[email: " + email + ", role: " + role +
               ", createdAt: " + createdAt +
               ", updatedAt: " + updatedAt + "]";
    }
}
