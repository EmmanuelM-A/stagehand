package com.ema.apigateway.execution.repositories.interfaces;

import com.ema.apigateway.execution.entities.JobExecution;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface JobExecutionRepository extends JpaRepository<JobExecution, UUID> {
}
