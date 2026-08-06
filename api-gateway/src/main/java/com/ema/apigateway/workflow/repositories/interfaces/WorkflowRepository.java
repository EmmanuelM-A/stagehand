package com.ema.apigateway.workflow.repositories.interfaces;

import com.ema.apigateway.workflow.entities.Workflow;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface WorkflowRepository extends JpaRepository<Workflow, UUID> {
}
