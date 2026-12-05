package com.ema.apigateway.workflow.entities;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;
import java.time.Instant;
import java.util.UUID;

@Entity
@Getter
@Table(name = "workflows")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Workflow {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(nullable = false)
    @Setter
    private String name;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "steps_archived_at")
    @Setter
    private Instant stepsArchivedAt;

    @Version
    @Column(nullable = false)
    @Setter
    private int version;

    @OneToMany(mappedBy = "workflow", cascade = CascadeType.REMOVE, orphanRemoval = true)
    private List<WorkflowStep> steps;

    public Workflow(UUID userId, String name) {
        this.userId = userId;
        this.name = name;
        this.createdAt = Instant.now();
        this.version = 0;
        this.steps = new ArrayList<>();
    }

    @Override
    public String toString() {
        return "Workflow[userId: " + userId + ", name: " + name + ", version: " + version + ", createdAt: " + createdAt + "]";
    }
}
