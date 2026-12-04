package com.ema.workerservice.execution.services;

import com.ema.shared.execution.JobExecutionStatus;
import com.ema.shared.execution.StepType;
import com.ema.shared.execution.WorkflowExecutionStatus;
import com.ema.shared.messaging.ExecutionEvent;
import com.ema.shared.messaging.JobMessage;
import com.ema.shared.steps.StepConfig;
import com.ema.workerservice.exceptions.NotFoundException;
import com.ema.workerservice.exceptions.StepFailedException;
import com.ema.workerservice.execution.dto.MarkJobFailure;
import com.ema.workerservice.execution.dto.NextJobMessage;
import com.ema.workerservice.execution.dto.UpdateJobExecution;
import com.ema.workerservice.execution.dto.WorkflowExecutionDetails;
import com.ema.workerservice.execution.entities.JobExecution;
import com.ema.workerservice.execution.entities.WorkflowExecution;
import com.ema.workerservice.execution.messaging.ExecutionEventPublisher;
import com.ema.workerservice.execution.messaging.JobPublisher;
import com.ema.workerservice.execution.repositories.JobExecutionRepository;
import com.ema.workerservice.execution.repositories.WorkflowExecutionRepository;
import com.ema.workerservice.steps.domain.StepContext;
import com.ema.workerservice.steps.entities.WorkflowStep;
import com.ema.workerservice.steps.handlers.StepHandler;
import com.ema.workerservice.steps.handlers.StepHandlerRegistry;
import com.ema.workerservice.steps.notify.Notifier;
import com.ema.workerservice.steps.notify.RunFailedNotification;
import com.ema.workerservice.steps.repositories.WorkflowStepRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class JobExecutionService {
    private static final Set<JobExecutionStatus> FINISHED_STATUSES = Set.of(
        JobExecutionStatus.COMPLETED,
        JobExecutionStatus.FAILED,
        JobExecutionStatus.CANCELLED
    );

    private final JobExecutionRepository jobExecutionRepository;
    private final WorkflowExecutionRepository workflowExecutionRepository;
    private final WorkflowStepRepository workflowStepRepository;
    private final StepHandlerRegistry stepHandlerRegistry;
    private final JobPublisher jobPublisher;
    private final TransactionTemplate transactionTemplate;
    private final ObjectMapper objectMapper;
    private final ExecutionEventPublisher executionEventPublisher;
    private final Notifier notifier;

    public void process(JobMessage message) {
        UUID jobExecutionId = message.jobExecutionId();

        JobExecution jobExecution = findJobExecutionOrThrow(jobExecutionId);

        if (jobExecution.getStatus() == JobExecutionStatus.COMPLETED) {
            log.info("Job '{}' already completed, skipping", jobExecutionId);
            return;
        }

        WorkflowExecution workflowExecution = findWorkflowExecutionOrThrow(jobExecution.getExecutionId());

        if (workflowExecution.getStatus() == WorkflowExecutionStatus.CANCELLED) {
            log.info("Workflow execution '{}' is cancelled, skipping job '{}'", workflowExecution.getId(), jobExecutionId);
            cancel(jobExecution);
            return;
        }

        WorkflowStep step = findWorkflowStepOrThrow(jobExecution.getStepId());
        StepHandler handler = findHandlerOrThrow(step.getStepType());
        StepConfig config = readConfig(step.getStepType(), step.getConfig());

        updateStatus(jobExecutionId, JobExecutionStatus.RUNNING);

        executionEventPublisher.publish(ExecutionEvent.job(
            workflowExecution.getId(), jobExecutionId, step.getId(), JobExecutionStatus.RUNNING
        ));

        handler.execute(new StepContext(
            jobExecutionId,
            workflowExecution.getId(),
            workflowExecution.getWorkflowId(),
            step.getId(),
            step.getStepType(),
            step.getStepOrder(),
            config,
            workflowExecution.getInputFileId()
        ));

        NextJobMessage nextJobMessage = completeAndFindNext(jobExecution, step);

        executionEventPublisher.publish(ExecutionEvent.job(
            workflowExecution.getId(), jobExecutionId, step.getId(), JobExecutionStatus.COMPLETED
        ));

        if (nextJobMessage.runCompleted()) {
            executionEventPublisher.publish(ExecutionEvent.run(
                workflowExecution.getId(), WorkflowExecutionStatus.COMPLETED
            ));
        }

        // Published only once the completion has committed, so the next job never starts ahead of this one.
        nextJobMessage.next().ifPresent(jobPublisher::publish);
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

    /**
     * Marks a job as failed, and transitions the workflow to FAILED if it was still RUNNING.
     * Called once a job has run out of retries, so the gateway can find and retry it.
     */
    public void markFailed(UUID jobExecutionId) {
        markFailed(jobExecutionId, null);
    }

    /**
     * Marks a job as failed, and transitions the workflow to FAILED if it was still RUNNING.
     * A null lastError keeps the error recorded by the last failed attempt.
     */
    public void markFailed(UUID jobExecutionId, String lastError) {
        MarkJobFailure failure = transactionTemplate.execute(txStatus -> {
            Optional<JobExecution> jobExecution = jobExecutionRepository.findJobExecutionById(jobExecutionId);

            if (jobExecution.isEmpty()) {
                return new MarkJobFailure(
                    false,
                    null,
                    null,
                    false,
                    null
                );
            }

            if (FINISHED_STATUSES.contains(jobExecution.get().getStatus())) {
                log.warn(
                    "Job '{}' is already {}, skipping",
                    jobExecutionId, jobExecution.get().getStatus()
                );
                return new MarkJobFailure(
                    false,
                    null,
                    null,
                    false,
                    null
                );
            }

            JobExecution failed = jobExecutionRepository.updateJobExecution(
                jobExecutionId, new UpdateJobExecution(JobExecutionStatus.FAILED, null, lastError)
            );

            boolean runFailed = workflowExecutionRepository.transitionStatus(
                jobExecution.get().getExecutionId(), WorkflowExecutionStatus.RUNNING, WorkflowExecutionStatus.FAILED
            );

            if (runFailed) {
                log.info("Workflow execution '{}' transitioned to FAILED", jobExecution.get().getExecutionId());
            }

            return new MarkJobFailure(
                true,
                jobExecution.get().getExecutionId(),
                jobExecution.get().getStepId(),
                runFailed,
                failed.getLastError()
            );
        });

        if (failure == null || !failure.wasFailureMarked()) {
            return;
        }

        executionEventPublisher.publish(ExecutionEvent.job(
            failure.workflowExecutionId(), jobExecutionId, failure.stepId(), JobExecutionStatus.FAILED
        ));

        if (failure.runFailed()) {
            executionEventPublisher.publish(ExecutionEvent.run(
                failure.workflowExecutionId(), WorkflowExecutionStatus.FAILED
            ));

            // The run is already FAILED, so a lookup or mail error must not reach the consumer and trigger a retry.
            try {
                WorkflowExecutionDetails details = workflowExecutionRepository.findRunOwner(
                    failure.workflowExecutionId()
                ).orElseThrow(() -> new NotFoundException(
                    "The workflow execution does not exist", "WORKFLOW_EXECUTION_NOT_FOUND"
                ));

                WorkflowStep failedStep = findWorkflowStepOrThrow(failure.stepId());

                notifier.sendRunFailed(new RunFailedNotification(
                    details.ownerEmail(),
                    details.workflowName(),
                    failure.workflowExecutionId(),
                    failedStep.getStepType(),
                    failedStep.getStepOrder(),
                    failure.lastErrorMessage()
                ));
            } catch (Exception e) {
                log.error(
                    "Failed to send run failed notification for workflow execution '{}'",
                    failure.workflowExecutionId(), e
                );
            }
        }
    }

    private NextJobMessage completeAndFindNext(JobExecution jobExecution, WorkflowStep step) {
        return transactionTemplate.execute(txStatus -> {
            jobExecutionRepository.updateJobExecution(
                jobExecution.getId(), new UpdateJobExecution(
                    JobExecutionStatus.COMPLETED, null, null
                )
            );

            // Re-read so a cancel recorded while the step was running stops the next step from being queued.
            WorkflowExecution workflowExecution = findWorkflowExecutionOrThrow(jobExecution.getExecutionId());

            if (workflowExecution.getStatus() != WorkflowExecutionStatus.RUNNING) {
                log.info(
                    "Workflow execution '{}' is {}, not queueing its next step",
                    workflowExecution.getId(), workflowExecution.getStatus()
                );
                return new NextJobMessage(Optional.empty(), false);
            }

            Optional<JobExecution> next = jobExecutionRepository.findNextJobExecution(
                workflowExecution.getId(), step.getStepOrder()
            );

            boolean runCompleted = false;

            if (next.isEmpty()) {
                runCompleted = workflowExecutionRepository.transitionStatus(
                    workflowExecution.getId(), WorkflowExecutionStatus.RUNNING, WorkflowExecutionStatus.COMPLETED
                );
            }

            if (runCompleted) log.info("Workflow execution '{}' completed", workflowExecution.getId());

            return new NextJobMessage(
                next.map(n -> new JobMessage(n.getId(), n.getExecutionId(), n.getStepId())),
                runCompleted
            );
        });
    }

    private void cancel(JobExecution jobExecution) {
        if (jobExecution.getStatus() != JobExecutionStatus.CANCELLED) {
            updateStatus(jobExecution.getId(), JobExecutionStatus.CANCELLED);

            executionEventPublisher.publish(ExecutionEvent.job(
                jobExecution.getExecutionId(),
                jobExecution.getId(),
                jobExecution.getStepId(),
                JobExecutionStatus.CANCELLED
            ));
        }
    }

    // Each status change commits on its own so RUNNING is visible while the work is in progress.
    private void updateStatus(UUID jobExecutionId, JobExecutionStatus status) {
        transactionTemplate.executeWithoutResult(txStatus ->
            jobExecutionRepository.updateJobExecution(jobExecutionId, new UpdateJobExecution(status, null, null))
        );
    }

    /**
     * Parses a step's config into its shared record. The gateway already checked it, so unknown keys are
     * ignored here, and anything that still can't be read fails the step rather than being retried.
     */
    private StepConfig readConfig(StepType stepType, String config) {
        String json = config == null || config.isBlank() ? "{}" : config;

        try {
            return objectMapper.readValue(json, stepType.configType());
        } catch (JacksonException e) {
            throw new StepFailedException(
                "The " + stepType.name() + " step's config could not be read", "INVALID_STEP_CONFIG"
            );
        }
    }

    private JobExecution findJobExecutionOrThrow(UUID jobExecutionId) {
        return jobExecutionRepository.findJobExecutionById(jobExecutionId)
            .orElseThrow(() -> new NotFoundException(
                "The provided job execution does not exist",
                "JOB_EXECUTION_NOT_FOUND"
            ));
    }

    private WorkflowExecution findWorkflowExecutionOrThrow(UUID workflowExecutionId) {
        return workflowExecutionRepository.findWorkflowExecutionById(workflowExecutionId)
            .orElseThrow(() -> new NotFoundException(
                "The provided workflow execution does not exist",
                "WORKFLOW_EXECUTION_NOT_FOUND"
            ));
    }

    private WorkflowStep findWorkflowStepOrThrow(UUID stepId) {
        return workflowStepRepository.findWorkflowStepById(stepId)
            .orElseThrow(() -> new NotFoundException(
                "The provided workflow step does not exist",
                "WORKFLOW_STEP_NOT_FOUND"
            ));
    }

    private StepHandler findHandlerOrThrow(StepType stepType) {
        return stepHandlerRegistry.getHandler(stepType)
            .orElseThrow(() -> new NotFoundException(
                "No handler found for step type: " + stepType,
                "STEP_HANDLER_NOT_FOUND"
            ));
    }
}
