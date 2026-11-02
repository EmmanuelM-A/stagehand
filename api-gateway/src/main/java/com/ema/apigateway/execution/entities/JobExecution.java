package com.ema.apigateway.execution.entities;

import com.ema.apigateway.execution.domain.JobExecutionStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Getter
@Table(name = "job_executions")
public class JobExecution {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "execution_id", nullable = false)
    private UUID executionId;

    @Column(name = "step_id", nullable = false)
    private UUID stepId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Setter
    private JobExecutionStatus status;

    @Column(name = "attempt_count", nullable = false)
    @Setter
    private int attemptCount;

    @Column(name = "last_error", columnDefinition = "text")
    @Setter
    private String lastError;

    @Column(name = "updated_at", nullable = false)
    @Setter
    private Instant updatedAt;

    protected JobExecution() {}
}
