package com.ema.apigateway.execution.repositories;

import com.ema.apigateway.execution.entities.JobExecution;
import com.ema.apigateway.execution.repositories.interfaces.JobExecutionRepositoryCustom;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface JobExecutionRepository extends JpaRepository<JobExecution, UUID>, JobExecutionRepositoryCustom {
}
