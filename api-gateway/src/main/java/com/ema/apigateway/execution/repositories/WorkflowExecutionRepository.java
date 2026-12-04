package com.ema.apigateway.execution.repositories;

import com.ema.apigateway.execution.entities.WorkflowExecution;
import com.ema.apigateway.execution.repositories.interfaces.WorkflowExecutionRepositoryCustom;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface WorkflowExecutionRepository extends JpaRepository<WorkflowExecution, UUID>, WorkflowExecutionRepositoryCustom {
}
