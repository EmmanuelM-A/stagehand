package com.ema.apigateway.auth.entities;

import com.ema.apigateway.auth.domain.UserRole;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Getter
@Table(name = "users")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class User {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, unique = true, length = 255)
    private String email;

    @Column(name = "password_hash", nullable = false)
    @Setter
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Setter
    private UserRole role;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public User(String email, String passwordHash, UserRole role, Instant createdAt) {
        this.email = email;
        this.passwordHash = passwordHash;
        this.role = role;
        this.createdAt = createdAt;
    }

    @Override
    public String toString() {
        return "User[email: " + email + ", role: " + role + ", createdAt: " + createdAt + "]";
    }
}
