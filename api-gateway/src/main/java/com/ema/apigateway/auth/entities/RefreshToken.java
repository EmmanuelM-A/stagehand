package com.ema.apigateway.auth.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Getter
@Table(name = "refresh_tokens")
public class RefreshToken {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false)
    @Setter
    private UUID userId;

    @Column(name = "token_hash")
    @Setter
    private String tokenHash;

    @Column(name = "expires_at", nullable = false)
    @Setter
    private Instant expiresAt;

    @Column(nullable = false)
    @Setter
    private boolean revoked;

    protected RefreshToken() {}

    @Override
    public String toString() {
        return "RefreshToken[" +
                "userId:" + userId +
                ", expiresAt:" + expiresAt +
                ", revoked:" + revoked +
                ']';
    }
}
