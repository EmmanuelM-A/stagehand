package com.ema.apigateway.workflow.entities;

import com.ema.shared.execution.StepType;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;
import org.hibernate.type.SqlTypes;

@Entity
@Getter
@Table(name = "workflow_steps")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class WorkflowStep {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "workflow_id", nullable = false)
    private UUID workflowId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "workflow_id", nullable = false, insertable = false, updatable = false)
    private Workflow workflow;

    @Column(name = "step_order", nullable = false)
    @Setter
    private int stepOrder;

    @Enumerated(EnumType.STRING)
    @Column(name = "step_type", nullable = false)
    private StepType stepType;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "config")
    @Setter
    private String config;

    @Column(name = "archived_at")
    private Instant archivedAt;

    public WorkflowStep(UUID workflowId, int stepOrder, StepType stepType, String config) {
        this.workflowId = workflowId;
        this.stepOrder = stepOrder;
        this.stepType = stepType;
        this.config = config;
    }

    @Override
    public String toString() {
        return "WorkflowStep[workflowId: " + workflowId + ", stepOrder: " + stepOrder + ", stepType: " + stepType + "]";
    }
}
