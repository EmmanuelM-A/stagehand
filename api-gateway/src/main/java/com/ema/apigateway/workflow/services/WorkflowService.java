package com.ema.apigateway.workflow.services;

import com.ema.apigateway.auth.entities.User;
import com.ema.apigateway.auth.repositories.UserRepository;
import com.ema.apigateway.execution.repositories.WorkflowExecutionRepository;
import com.ema.apigateway.exceptions.BadRequestException;
import com.ema.apigateway.exceptions.ConflictException;
import com.ema.apigateway.exceptions.ForbiddenException;
import com.ema.apigateway.exceptions.NotFoundException;
import com.ema.apigateway.workflow.dto.*;
import com.ema.apigateway.workflow.entities.Workflow;
import com.ema.apigateway.workflow.entities.WorkflowStep;
import com.ema.apigateway.workflow.repositories.WorkflowRepository;
import com.ema.apigateway.workflow.repositories.WorkflowStepRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;

@Service
@Slf4j
public class WorkflowService {

    private final UserRepository userRepository;
    private final WorkflowRepository workflowRepository;
    private final WorkflowStepRepository workflowStepRepository;
    private final WorkflowExecutionRepository workflowExecutionRepository;
    private final StepConfigValidator stepConfigValidator;

    public WorkflowService(
        UserRepository userRepository,
        WorkflowRepository workflowRepository,
        WorkflowStepRepository workflowStepRepository,
        WorkflowExecutionRepository workflowExecutionRepository,
        StepConfigValidator stepConfigValidator
    ) {
        this.userRepository = userRepository;
        this.workflowRepository = workflowRepository;
        this.workflowStepRepository = workflowStepRepository;
        this.workflowExecutionRepository = workflowExecutionRepository;
        this.stepConfigValidator = stepConfigValidator;
    }

    @Transactional
    public ViewableWorkflow createWorkflow(CreateWorkflow data, UUID userId) {
        if (data == null) {
            throw new BadRequestException(
                "No workflow data provided",
                "CREATE_WORKFLOW_ERROR"
            );
        }

        if (data.steps().isEmpty()) {
            throw new BadRequestException(
                "No steps provided",
                "CREATE_WORKFLOW_ERROR"
            );
        }

        for (int i = 0; i < data.steps().size(); i++) {
            CreateWorkflowStep stepData = data.steps().get(i);
            stepConfigValidator.validate(stepData.stepType(), stepData.config(), "steps[" + i + "].config");
        }

        verifyUserExists(userId);

        Workflow workflow = new Workflow(userId, data.name());

        Workflow savedWorkflow = workflowRepository.create(workflow);

        List<WorkflowStep> steps = new ArrayList<>();

        for(int i = 0; i < data.steps().size(); i++) {
            CreateWorkflowStep stepData = data.steps().get(i);
            WorkflowStep step = new WorkflowStep(
                savedWorkflow.getId(),
                i,
                stepData.stepType(),
                stepData.config()
            );
            steps.add(step);
        }

        int stepsSaved = workflowStepRepository.createMany(steps);

        log.debug("The workflow '{}' has been created with {} steps", savedWorkflow.getName(), stepsSaved);

        return new ViewableWorkflow(
            savedWorkflow.getId(),
            savedWorkflow.getUserId(),
            savedWorkflow.getName(),
            savedWorkflow.getCreatedAt(),
            savedWorkflow.getVersion()
        );
    }

    public ViewableWorkflow getWorkflowById(UUID workflowId, UUID userId) {
        verifyUserExists(userId);

        Optional<Workflow> workflowFound = workflowRepository.findWorkflowById(workflowId);

        if (workflowFound.isEmpty()) {
            throw new NotFoundException(
                "No workflow found with the provided ID",
                "WORKFLOW_NOT_FOUND"
            );
        }

        Workflow workflow = workflowFound.get();

        if(!workflow.getUserId().equals(userId)) {
            throw new ForbiddenException(
                "User does not have permission to access this workflow",
                "WORKFLOW_ACCESS_DENIED"
            );
        }

        return new ViewableWorkflow(
            workflow.getId(),
            workflow.getUserId(),
            workflow.getName(),
            workflow.getCreatedAt(),
            workflow.getVersion()
        );
    }

    public Page<ViewableWorkflow> getAllWorkflowsForUser(UUID userId, Pageable pageable) {
        verifyUserExists(userId);

        Page<Workflow> workflows = workflowRepository.listWorkflowsForUser(userId, pageable);

        return workflows.map(workflow -> new ViewableWorkflow(
            workflow.getId(),
            workflow.getUserId(),
            workflow.getName(),
            workflow.getCreatedAt(),
            workflow.getVersion()
        ));
    }


    public Page<ViewableWorkflowStep> getStepsForWorkflow(UUID workflowId, UUID userId, Pageable pageable) {
        verifyUserExists(userId);

        Workflow workflow = verifyWorkflowExists(workflowId);

        if (!workflow.getUserId().equals(userId)) {
            throw new ForbiddenException(
                "User does not have permission to access this workflow",
                "WORKFLOW_ACCESS_DENIED"
            );
        }

        Page<WorkflowStep> steps = workflowStepRepository.listWorkflowStepsForWorkflow(workflowId, pageable);

        return steps.map(ViewableWorkflowStep::toViewable);
    }

    public List<ViewableWorkflowStep> getAllStepsForWorkflow(UUID workflowId, UUID userId) {
        verifyUserExists(userId);

        Workflow workflow = verifyWorkflowExists(workflowId);

        if (!workflow.getUserId().equals(userId)) {
            throw new ForbiddenException(
                "User does not have permission to access this workflow",
                "WORKFLOW_ACCESS_DENIED"
            );
        }

        return workflowStepRepository.listWorkflowStepsForWorkflow(workflowId).stream()
            .map(ViewableWorkflowStep::toViewable)
            .toList();
    }

    @Transactional
    public ViewableWorkflow updateWorkflow(UpdateWorkflow data, UUID userId, UUID workflowId) {
        if (data == null) {
            throw new BadRequestException(
                "No workflow data provided",
                "UPDATE_WORKFLOW_ERROR"
            );
        }

        verifyUserExists(userId);

        Workflow workflow = verifyWorkflowExists(workflowId);

        if(!workflow.getUserId().equals(userId)) {
            throw new ForbiddenException(
                "User does not have permission to update this workflow",
                "WORKFLOW_UPDATE_DENIED"
            );
        }

        if (data.newName().isPresent()) {
            workflow.setName(data.newName().get());
        }

        // Fails with a conflict when the client edited an older version of the workflow.
        workflow.setVersion(data.version());

        Workflow updatedWorkflow = workflowRepository.updateWorkflow(
            workflow, userId
        );

        return new ViewableWorkflow(
            updatedWorkflow.getId(),
            updatedWorkflow.getUserId(),
            updatedWorkflow.getName(),
            updatedWorkflow.getCreatedAt(),
            updatedWorkflow.getVersion()
        );
    }

    /**
     * Replaces a workflow's steps with the given ordered list. Listed steps with an ID are kept and updated,
     * steps without one are added, and active steps left out are archived, so past runs still reference them.
     * A kept step whose type changes is archived and added again as a new step.
     */
    @Transactional
    public List<WorkflowStep> replaceWorkflowSteps(UUID userId, UUID workflowId, ReplaceWorkflowSteps data) {
        if (data == null || data.steps() == null || data.steps().isEmpty()) {
            throw new BadRequestException(
                "No workflow steps provided",
                "WORKFLOW_STEPS_REQUIRED"
            );
        }

        verifyUserExists(userId);

        Workflow workflow = verifyWorkflowExists(workflowId);

        if(!workflow.getUserId().equals(userId)) {
            throw new ForbiddenException(
                "User does not have permission to update this workflow's steps",
                "WORKFLOW_STEPS_UPDATE_DENIED"
            );
        }

        if (workflowExecutionRepository.hasActiveExecutionForWorkflow(workflowId)) {
            throw new ConflictException(
                "The workflow's steps cannot be changed while one of its runs is pending or running",
                "WORKFLOW_HAS_ACTIVE_EXECUTION"
            );
        }

        Map<UUID, WorkflowStep> activeSteps = new HashMap<>();
        for (WorkflowStep existing : workflowStepRepository.listWorkflowStepsForWorkflow(workflowId)) {
            activeSteps.put(existing.getId(), existing);
        }

        Set<UUID> listedIds = new HashSet<>();

        for (int i = 0; i < data.steps().size(); i++) {
            ReplaceWorkflowStep stepData = data.steps().get(i);

            stepConfigValidator.validate(stepData.stepType(), stepData.config(), "steps[" + i + "].config");

            if (stepData.id() == null) continue;

            if (!listedIds.add(stepData.id())) {
                throw new BadRequestException(
                    "A workflow step can only be listed once",
                    "DUPLICATE_WORKFLOW_STEP"
                );
            }

            if (!activeSteps.containsKey(stepData.id())) {
                throw new NotFoundException(
                    "No active step with the provided ID was found in this workflow",
                    "WORKFLOW_STEP_NOT_FOUND"
                );
            }
        }

        Instant now = Instant.now();

        workflow.setVersion(data.version());
        workflow.setStepsArchivedAt(now);

        // Fails with a conflict when the client edited an older version of the workflow.
        workflowRepository.updateWorkflow(workflow, userId);

        Set<UUID> keptIds = new HashSet<>();
        List<WorkflowStep> keptSteps = new ArrayList<>();
        List<WorkflowStep> newSteps = new ArrayList<>();

        for (int i = 0; i < data.steps().size(); i++) {
            ReplaceWorkflowStep stepData = data.steps().get(i);
            WorkflowStep existing = stepData.id() == null ? null : activeSteps.get(stepData.id());

            if (existing == null || existing.getStepType() != stepData.stepType()) {
                newSteps.add(new WorkflowStep(workflowId, i, stepData.stepType(), stepData.config()));
                continue;
            }

            existing.setStepOrder(i);
            existing.setConfig(stepData.config());
            keptSteps.add(existing);
            keptIds.add(existing.getId());
        }

        List<UUID> archivedIds = activeSteps.keySet().stream()
            .filter(id -> !keptIds.contains(id))
            .toList();

        workflowStepRepository.archiveWorkflowSteps(archivedIds, now);
        workflowStepRepository.updateMany(keptSteps, workflowId);
        workflowStepRepository.createMany(newSteps);

        log.debug(
            "Replaced the steps of workflow '{}': {} kept, {} added, {} archived",
            workflowId, keptSteps.size(), newSteps.size(), archivedIds.size()
        );

        return workflowStepRepository.listWorkflowStepsForWorkflow(workflowId);
    }

    @Transactional
    public void deleteWorkflow(UUID workflowId, UUID userId) {
        verifyUserExists(userId);

        Workflow workflow = verifyWorkflowExists(workflowId);

        if (!workflow.getUserId().equals(userId)) {
            throw new ForbiddenException(
                "User does not have permission to delete this workflow",
                "WORKFLOW_DELETE_DENIED"
            );
        }

        workflowStepRepository.deleteWorkflowStepsForWorkflow(workflowId);
        workflowRepository.deleteWorkflowById(workflowId);
    }

    private void verifyUserExists(UUID userId) {
        Optional<User> userFound = userRepository.findUserById(userId);

        if (userFound.isEmpty()) {
            throw new NotFoundException(
                "No user found with the provided ID",
                "USER_NOT_FOUND"
            );
        }

        // If the user is found, we don't need to return it since we're only checking existence
    }

    private Workflow verifyWorkflowExists(UUID workflowId) {
        Optional<Workflow> workflowFound = workflowRepository.findWorkflowById(workflowId);

        if (workflowFound.isEmpty()) {
            throw new NotFoundException(
                "No workflow found with the provided ID",
                "WORKFLOW_NOT_FOUND"
            );
        }

        return workflowFound.get();
    }
}
