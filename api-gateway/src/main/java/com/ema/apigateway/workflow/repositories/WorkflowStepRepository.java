package com.ema.apigateway.workflow.repositories;

import com.ema.apigateway.workflow.entities.WorkflowStep;
import com.ema.apigateway.workflow.repositories.interfaces.WorkflowStepRepositoryCustom;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface WorkflowStepRepository extends JpaRepository<WorkflowStep, UUID>, WorkflowStepRepositoryCustom {
}
