package com.ema.apigateway.workflow.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Getter
@Table(name = "workflows")
public class Workflow {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(nullable = false, length = 255)
    @Setter
    private String name;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Version
    @Column(nullable = false)
    @Setter
    private int version;

    protected Workflow() {}

    @Override
    public String toString() {
        return "Workflow[userId: " + userId + ", name: " + name + ", version: " + version + ", createdAt: " + createdAt + "]";
    }
}
