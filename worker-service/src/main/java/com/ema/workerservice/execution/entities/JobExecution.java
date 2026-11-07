package com.ema.workerservice.execution.entities;

import com.ema.shared.execution.JobExecutionStatus;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Getter
@Table(name = "job_executions")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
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

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at")
    @Setter
    private Instant updatedAt;

    @Column(name = "started_at")
    @Setter
    private Instant startedAt;

    @Column(name = "finished_at")
    @Setter
    private Instant finishedAt;

    public JobExecution(
        UUID executionId,
        UUID stepId
    ) {
        this.executionId = executionId;
        this.stepId = stepId;
        this.status = JobExecutionStatus.PENDING;
        this.attemptCount = 0;
        this.createdAt = Instant.now();
        this.updatedAt = null;
    }

    @Override
    public String toString() {
        return "JobExecution[executionId: " + executionId + ", stepId: " + stepId + ", status: " + status +
            ", attemptCount: " + attemptCount + ", lastError: " + lastError + ", createdAt: " + createdAt +
            ", updatedAt: " + updatedAt + ", startedAt: " + startedAt + ", finishedAt: " + finishedAt + "]";
    }
}
