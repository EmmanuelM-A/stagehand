package com.ema.apigateway.workflow.entities;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import lombok.Getter;
import lombok.Setter;

import java.util.UUID;
import org.hibernate.type.SqlTypes;

@Entity
@Getter
@Table(name = "workflow_steps")
public class WorkflowStep {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "workflow_id", nullable = false)
    private UUID workflowId;

    @Column(name = "step_order", nullable = false)
    @Setter
    private int stepOrder;

    @Column(name = "step_type", nullable = false, length = 50)
    private String stepType;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "config")
    @Setter
    private String config;

    protected WorkflowStep() {}
}
