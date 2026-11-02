package com.ema.workerservice.execution.services;

import com.ema.shared.messaging.JobMessage;
import com.ema.workerservice.execution.repositories.JobExecutionRepository;

public class JobExecutionService {
    private JobExecutionRepository jobExecutionRepository;

    public JobExecutionService(JobExecutionRepository jobExecutionRepository) {
        this.jobExecutionRepository = jobExecutionRepository;
    }

    public void process(JobMessage message) {
        jobExecutionRepository.up
    }
}
