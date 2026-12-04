package com.ema.workerservice.steps.repositories;

import com.ema.workerservice.steps.entities.WorkflowStep;
import com.ema.workerservice.steps.repositories.interfaces.WorkflowStepRepositoryCustom;
import org.springframework.data.repository.Repository;

import java.util.UUID;

public interface WorkflowStepRepository extends Repository<WorkflowStep, UUID>, WorkflowStepRepositoryCustom {}
