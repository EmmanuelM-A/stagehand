package com.ema.workerservice.execution.entities;

import com.ema.shared.execution.WorkflowExecutionStatus;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Entity
@Getter
@Table(name = "workflow_executions")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class WorkflowExecution {
    @Id
    private UUID id;

    @Column(name = "workflow_id", nullable = false)
    private UUID workflowId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private WorkflowExecutionStatus status;

    @Column(name = "input_file_id")
    private UUID inputFileId;

    @Column(name = "report_file_id")
    private UUID reportFileId;

    @Column(name = "started_at", nullable = false)
    private Instant startedAt;

    @Column(name = "finished_at")
    private Instant finishedAt;

    @Override
    public String toString() {
        return "WorkflowExecution[id: " + id + ", workflowId: " + workflowId + ", status: " + status +
            ", inputFileId: " + inputFileId + ", reportFileId: " + reportFileId +
            ", startedAt: " + startedAt + ", finishedAt: " + finishedAt + "]";
    }
}
