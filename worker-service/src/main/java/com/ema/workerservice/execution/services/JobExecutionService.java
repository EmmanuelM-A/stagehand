package com.ema.workerservice.execution.services;

import com.ema.shared.execution.JobExecutionStatus;
import com.ema.shared.messaging.JobMessage;
import com.ema.workerservice.exceptions.NotFoundException;
import com.ema.workerservice.execution.dto.UpdateJobExecution;
import com.ema.workerservice.execution.repositories.JobExecutionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.UUID;

@Service
public class JobExecutionService {
    private final JobExecutionRepository jobExecutionRepository;
    private final TransactionTemplate transactionTemplate;

    public JobExecutionService(JobExecutionRepository jobExecutionRepository, TransactionTemplate transactionTemplate) {
        this.jobExecutionRepository = jobExecutionRepository;
        this.transactionTemplate = transactionTemplate;
    }

    public void process(JobMessage message) {
        UUID jobExecutionId = message.jobExecutionId();

        jobExecutionRepository.findJobExecutionById(jobExecutionId)
            .orElseThrow(() -> new NotFoundException(
                "The provided job execution does not exist",
                "JOB_EXECUTION_NOT_FOUND"
            ));

        updateStatus(jobExecutionId, JobExecutionStatus.RUNNING);

        doWork();

        updateStatus(jobExecutionId, JobExecutionStatus.COMPLETED);
    }

    // Each status change commits on its own so RUNNING is visible while the work is in progress.
    private void updateStatus(UUID jobExecutionId, JobExecutionStatus status) {
        transactionTemplate.executeWithoutResult(txStatus ->
            jobExecutionRepository.updateJobExecution(jobExecutionId, new UpdateJobExecution(status, null, null))
        );
    }

    private void doWork() {
        try {
            Thread.sleep(2000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Job execution was interrupted", e);
        }
    }
}
