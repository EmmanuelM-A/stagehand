package com.ema.workerservice.steps.entities;

import com.ema.shared.execution.StepType;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.UUID;

@Entity
@Getter
@Immutable
@Table(name = "workflow_steps")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class WorkflowStep {
    @Id
    private UUID id;

    @Column(name = "workflow_id", nullable = false)
    private UUID workflowId;

    @Column(name = "step_order", nullable = false)
    private int stepOrder;

    @Enumerated(EnumType.STRING)
    @Column(name = "step_type", nullable = false)
    private StepType stepType;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "config")
    private String config;

    @Override
    public String toString() {
        return "WorkflowStep[id: " + id + ", workflowId: " + workflowId + ", stepOrder: " + stepOrder +
            ", stepType: " + stepType + "]";
    }
}
