package com.ema.workerservice.execution.services;

import com.ema.shared.execution.JobExecutionStatus;
import com.ema.shared.messaging.JobMessage;
import com.ema.workerservice.config.settings.WorkerSettings;
import com.ema.workerservice.exceptions.NotFoundException;
import com.ema.workerservice.execution.dto.UpdateJobExecution;
import com.ema.workerservice.execution.entities.JobExecution;
import com.ema.workerservice.execution.repositories.JobExecutionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class JobExecutionService {
    private final JobExecutionRepository jobExecutionRepository;
    private final TransactionTemplate transactionTemplate;
    private final WorkerSettings workerSettings;

    public void process(JobMessage message) {
        UUID jobExecutionId = message.jobExecutionId();

        JobExecution jobExecution = findJobExecutionOrThrow(jobExecutionId);

        if (jobExecution.getStatus() == JobExecutionStatus.COMPLETED) {
            log.info("Job '{}' already completed, skipping", jobExecutionId);
            return;
        }

        updateStatus(jobExecutionId, JobExecutionStatus.RUNNING);

        doWork();

        updateStatus(jobExecutionId, JobExecutionStatus.COMPLETED);
    }

    public int incrementAttemptCount(UUID jobExecutionId, String errorMessage) {
        return transactionTemplate.execute(txStatus -> {
            JobExecution jobExecution = findJobExecutionOrThrow(jobExecutionId);

            int newAttemptCount = jobExecution.getAttemptCount() + 1;

            jobExecutionRepository.updateJobExecution(
                jobExecutionId, new UpdateJobExecution(null, newAttemptCount, errorMessage)
            );

            return newAttemptCount;
        });
    }

    // Each status change commits on its own so RUNNING is visible while the work is in progress.
    private void updateStatus(UUID jobExecutionId, JobExecutionStatus status) {
        transactionTemplate.executeWithoutResult(txStatus ->
            jobExecutionRepository.updateJobExecution(jobExecutionId, new UpdateJobExecution(status, null, null))
        );
    }

    private JobExecution findJobExecutionOrThrow(UUID jobExecutionId) {
        return jobExecutionRepository.findJobExecutionById(jobExecutionId)
            .orElseThrow(() -> new NotFoundException(
                "The provided job execution does not exist",
                "JOB_EXECUTION_NOT_FOUND"
            ));
    }

    // Stands in for real step work until the step handlers exist.
    private void doWork() {
        try {
            Thread.sleep(workerSettings.simulatedWorkDuration().toMillis());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Job execution was interrupted", e);
        }
    }
}
