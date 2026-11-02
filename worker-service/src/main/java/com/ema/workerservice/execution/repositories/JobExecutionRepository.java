package com.ema.workerservice.execution.repositories;

import com.ema.workerservice.execution.entities.JobExecution;
import com.ema.workerservice.execution.repositories.interfaces.JobExecutionRepositoryCustom;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface JobExecutionRepository extends JpaRepository<JobExecution, UUID>, JobExecutionRepositoryCustom {}
