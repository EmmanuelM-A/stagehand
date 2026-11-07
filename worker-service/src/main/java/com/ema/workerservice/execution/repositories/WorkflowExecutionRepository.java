package com.ema.workerservice.execution.repositories;

import com.ema.workerservice.execution.entities.WorkflowExecution;

import com.ema.workerservice.execution.repositories.interfaces.WorkflowExecutionRepositoryCustom;
import org.springframework.data.repository.Repository;

import java.util.UUID;

public interface WorkflowExecutionRepository extends Repository<WorkflowExecution, UUID>, WorkflowExecutionRepositoryCustom {}
