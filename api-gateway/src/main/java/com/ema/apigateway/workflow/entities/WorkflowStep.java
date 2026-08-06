package com.ema.apigateway.workflow.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.util.UUID;

@Entity
@Getter
@Table(name = "workflow_steps")
public class WorkflowStep {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "workflow_id", nullable = false)
    @Setter
    private UUID workflowId;

    @Column(name = "step_order", nullable = false)
    @Setter
    private int stepOrder;

    @Column(name = "step_type", nullable = false, length = 50)
    @Setter
    private String stepType;

    @Column(columnDefinition = "jsonb")
    @Setter
    private String config;

    protected WorkflowStep() {}
}
