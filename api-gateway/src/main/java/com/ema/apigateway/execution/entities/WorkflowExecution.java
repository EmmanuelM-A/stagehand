package com.ema.apigateway.execution.entities;

import com.ema.shared.execution.WorkflowExecutionStatus;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Getter
@Table(name = "workflow_executions")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class WorkflowExecution {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "workflow_id", nullable = false)
    private UUID workflowId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Setter
    private WorkflowExecutionStatus status;

    @Column(name = "started_at", nullable = false)
    private Instant startedAt;

    @Column(name = "finished_at")
    @Setter
    private Instant finishedAt;

    public WorkflowExecution(
        UUID workflowId
    ) {
        this.workflowId = workflowId;
        this.status = WorkflowExecutionStatus.PENDING;
        this.startedAt = Instant.now();
        this.finishedAt = null;
    }
}
