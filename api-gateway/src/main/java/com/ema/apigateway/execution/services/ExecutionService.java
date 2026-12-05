package com.ema.apigateway.execution.services;

import com.ema.apigateway.auth.repositories.UserRepository;
import com.ema.apigateway.exceptions.BadRequestException;
import com.ema.apigateway.exceptions.ConflictException;
import com.ema.apigateway.exceptions.ForbiddenException;
import com.ema.apigateway.exceptions.NotFoundException;
import com.ema.apigateway.execution.dto.ExecutionSnapshot;
import com.ema.apigateway.execution.dto.ViewableJobExecution;
import com.ema.apigateway.execution.dto.ViewableWorkflowExecution;
import com.ema.apigateway.execution.entities.JobExecution;
import com.ema.apigateway.execution.entities.WorkflowExecution;
import com.ema.apigateway.execution.messaging.JobReadyEvent;
import com.ema.apigateway.execution.repositories.JobExecutionRepository;
import com.ema.apigateway.execution.repositories.WorkflowExecutionRepository;
import com.ema.apigateway.files.services.FileService;
import com.ema.apigateway.workflow.entities.Workflow;
import com.ema.apigateway.workflow.entities.WorkflowStep;
import com.ema.apigateway.workflow.repositories.WorkflowRepository;
import com.ema.apigateway.workflow.repositories.WorkflowStepRepository;
import com.ema.shared.execution.JobExecutionStatus;
import com.ema.shared.execution.StepType;
import com.ema.shared.execution.WorkflowExecutionStatus;
import com.ema.shared.messaging.ExecutionEvent;
import com.ema.shared.messaging.JobMessage;
import jakarta.validation.constraints.NotNull;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@Validated
public class ExecutionService {
    private static final Set<WorkflowExecutionStatus> CANCELLABLE_STATUSES = Set.of(
        WorkflowExecutionStatus.PENDING,
        WorkflowExecutionStatus.RUNNING
    );
    private static final Set<StepType> FILE_STEP_TYPES = EnumSet.of(
        StepType.VALIDATE,
        StepType.TRANSFORM,
        StepType.GENERATE_REPORT
    );

    private final UserRepository userRepository;
    private final WorkflowRepository workflowRepository;
    private final WorkflowStepRepository workflowStepRepository;
    private final WorkflowExecutionRepository workflowExecutionRepository;
    private final JobExecutionRepository jobExecutionRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final FileService fileService;

    public ExecutionService(
        UserRepository userRepository,
        WorkflowRepository workflowRepository,
        WorkflowStepRepository workflowStepRepository,
        WorkflowExecutionRepository workflowExecutionRepository,
        JobExecutionRepository jobExecutionRepository,
        ApplicationEventPublisher eventPublisher,
        FileService fileService
    ) {
        this.userRepository = userRepository;
        this.workflowRepository = workflowRepository;
        this.workflowStepRepository = workflowStepRepository;
        this.workflowExecutionRepository = workflowExecutionRepository;
        this.jobExecutionRepository = jobExecutionRepository;
        this.eventPublisher = eventPublisher;
        this.fileService = fileService;
    }

    @Transactional
    public ViewableWorkflowExecution startExecution(@NotNull UUID workflowId, @NotNull UUID userId, UUID fileId) {
        findOrThrowUser(userId);

        findOwnedWorkflowOrThrow(workflowId, userId);

        List<WorkflowStep> steps = workflowStepRepository.listWorkflowStepsForWorkflow(workflowId);

        if (steps.isEmpty()) {
            throw new ConflictException(
                "The workflow with the provided ID does not have any steps defined",
                "WORKFLOW_NO_STEPS"
            );
        }

        boolean needsInputFile = steps.stream().anyMatch(step -> FILE_STEP_TYPES.contains(step.getStepType()));

        if (needsInputFile && fileId == null) {
            throw new BadRequestException(
                "The workflow has steps that read a file, so a file ID must be provided",
                "INPUT_FILE_REQUIRED"
            );
        }

        if (fileId != null) {
            fileService.getFile(userId, fileId);
        }

        WorkflowExecution workflowExecution = new WorkflowExecution(workflowId, fileId);
        workflowExecution.setStatus(WorkflowExecutionStatus.RUNNING);

        WorkflowExecution created = workflowExecutionRepository.create(workflowExecution);

        // One PENDING job per step, created up front so progress, history and retry can all read from the rows.
        List<JobExecution> jobExecutions = steps.stream()
            .map(step -> new JobExecution(created.getId(), step.getId()))
            .toList();

        jobExecutionRepository.createMany(jobExecutions);

        publishJob(jobExecutions.get(0));

        return ViewableWorkflowExecution.toViewable(created);
    }

    public ViewableWorkflowExecution getExecution(@NotNull UUID workflowExecutionId, @NotNull UUID userId) {
        findOrThrowUser(userId);

        WorkflowExecution workflowExecution = findOwnedWorkflowExecutionOrThrow(workflowExecutionId, userId);

        return ViewableWorkflowExecution.toViewable(workflowExecution);
    }

    public Page<ViewableJobExecution> listJobsForExecution(
        @NotNull UUID workflowExecutionId,
        @NotNull UUID userId,
        @NotNull Pageable pageable
    ) {
        findOrThrowUser(userId);

        findOwnedWorkflowExecutionOrThrow(workflowExecutionId, userId);

        Page<JobExecution> jobExecutions = jobExecutionRepository.listJobExecutionsForWorkflowExecution(
            workflowExecutionId, pageable
        );

        Map<UUID, WorkflowStep> stepsById = findStepsForJobs(jobExecutions.getContent());

        return jobExecutions.map(job -> ViewableJobExecution.toViewable(job, stepsById.get(job.getStepId())));
    }

    public Page<ViewableWorkflowExecution> listExecutions(
        @NotNull UUID workflowId,
        @NotNull UUID userId,
        @NotNull Pageable pageable
    ) {
        findOrThrowUser(userId);

        findOwnedWorkflowOrThrow(workflowId, userId);

        return workflowExecutionRepository.listWorkflowExecutionsForWorkflow(workflowId, pageable)
            .map(ViewableWorkflowExecution::toViewable);
    }

    /**
     * Cancels a workflow execution and all of its pending job executions. Running jobs are not
     * interrupted; the worker must check the execution status before starting the next one.
     */
    @Transactional
    public ViewableWorkflowExecution cancelExecution(@NotNull UUID workflowExecutionId, @NotNull UUID userId) {
        findOrThrowUser(userId);

        WorkflowExecution workflowExecution = findOwnedWorkflowExecutionOrThrow(workflowExecutionId, userId);

        if (!CANCELLABLE_STATUSES.contains(workflowExecution.getStatus())) {
            throw new ConflictException(
                "The workflow execution with the provided ID has already finished and cannot be cancelled",
                "WORKFLOW_EXECUTION_NOT_CANCELLABLE"
            );
        }

        WorkflowExecution cancelled = workflowExecutionRepository.updateStatus(
            workflowExecutionId, WorkflowExecutionStatus.CANCELLED
        );

        jobExecutionRepository.cancelPendingJobExecutions(workflowExecutionId);

        eventPublisher.publishEvent(ExecutionEvent.run(
            workflowExecutionId,
            WorkflowExecutionStatus.CANCELLED
        ));

        return ViewableWorkflowExecution.toViewable(cancelled);
    }

    // Resumes from the first failed step; steps that already completed are not run again.
    @Transactional
    public ViewableWorkflowExecution retryExecution(@NotNull UUID workflowExecutionId, @NotNull UUID userId) {
        findOrThrowUser(userId);

        WorkflowExecution workflowExecution = findOwnedWorkflowExecutionOrThrow(workflowExecutionId, userId);

        if (workflowExecution.getStatus() != WorkflowExecutionStatus.FAILED) {
            throw new ConflictException(
                "The workflow execution with the provided ID is not in a failed state and cannot be retried",
                "WORKFLOW_EXECUTION_NOT_FAILED"
            );
        }

        Workflow workflow = findOwnedWorkflowOrThrow(workflowExecution.getWorkflowId(), userId);

        if (workflow.getStepsArchivedAt() != null && workflow.getStepsArchivedAt().isAfter(workflowExecution.getStartedAt())) {
            throw new ConflictException(
                "The workflow's steps have changed since this run started, so it cannot be retried. Start a new run instead",
                "WORKFLOW_STEPS_CHANGED"
            );
        }

        JobExecution failedJobExecution = jobExecutionRepository.findFirstJobExecutionByStatus(
            workflowExecutionId, JobExecutionStatus.FAILED
        ).orElseThrow(() -> new ConflictException(
            "The workflow execution with the provided ID has no failed job to retry",
            "WORKFLOW_EXECUTION_NO_FAILED_JOB"
        ));

        jobExecutionRepository.resetJobExecution(failedJobExecution.getId());

        WorkflowExecution retried = workflowExecutionRepository.updateStatus(
            workflowExecutionId, WorkflowExecutionStatus.RUNNING
        );

        publishJob(failedJobExecution);

        eventPublisher.publishEvent(ExecutionEvent.run(
            workflowExecutionId,
            WorkflowExecutionStatus.RUNNING
        ));

        return ViewableWorkflowExecution.toViewable(retried);
    }

    public ExecutionSnapshot getExecutionSnapshot(@NotNull UUID workflowExecutionId, @NotNull UUID userId) {
        findOrThrowUser(userId);

        WorkflowExecution workflowExecution = findOwnedWorkflowExecutionOrThrow(workflowExecutionId, userId);

        List<JobExecution> jobExecutions = jobExecutionRepository.listJobExecutionsForWorkflowExecution(workflowExecutionId);

        Map<UUID, WorkflowStep> stepsById = findStepsForJobs(jobExecutions);

        return new ExecutionSnapshot(
            ViewableWorkflowExecution.toViewable(workflowExecution),
            jobExecutions.stream()
                .map(job -> ViewableJobExecution.toViewable(job, stepsById.get(job.getStepId())))
                .toList()
        );
    }

    // Includes archived steps, since a past run's jobs can point at steps that were since removed or replaced.
    private Map<UUID, WorkflowStep> findStepsForJobs(List<JobExecution> jobExecutions) {
        List<UUID> stepIds = jobExecutions.stream().map(JobExecution::getStepId).distinct().toList();

        return workflowStepRepository.findWorkflowStepsByIds(stepIds).stream()
            .collect(Collectors.toMap(WorkflowStep::getId, Function.identity()));
    }

    private void publishJob(JobExecution jobExecution) {
        eventPublisher.publishEvent(new JobReadyEvent(new JobMessage(
            jobExecution.getId(),
            jobExecution.getExecutionId(),
            jobExecution.getStepId()
        )));
    }

    private void findOrThrowUser(UUID userId) {
        userRepository.findUserById(userId).orElseThrow(
            () -> new NotFoundException("The user with the provided ID does not exist", "USER_NOT_FOUND")
        );
    }

    private Workflow findOwnedWorkflowOrThrow(UUID workflowId, UUID userId) {
        Workflow workflow = workflowRepository.findWorkflowById(workflowId).orElseThrow(
            () -> new NotFoundException("The workflow with the provided ID does not exist", "WORKFLOW_NOT_FOUND")
        );

        if (!workflow.getUserId().equals(userId)) {
            throw new ForbiddenException(
                "User does not have permission to access this workflow",
                "WORKFLOW_ACCESS_DENIED"
            );
        }

        return workflow;
    }

    private WorkflowExecution findOwnedWorkflowExecutionOrThrow(UUID workflowExecutionId, UUID userId) {
        WorkflowExecution workflowExecution = workflowExecutionRepository.findWorkflowExecutionById(workflowExecutionId)
            .orElseThrow(() -> new NotFoundException(
                "The workflow execution with the provided ID does not exist",
                "WORKFLOW_EXECUTION_NOT_FOUND"
            ));

        findOwnedWorkflowOrThrow(workflowExecution.getWorkflowId(), userId);

        return workflowExecution;
    }
}
