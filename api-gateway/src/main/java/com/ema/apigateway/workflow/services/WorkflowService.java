package com.ema.apigateway.workflow.services;

import com.ema.apigateway.auth.entities.User;
import com.ema.apigateway.auth.repositories.UserRepository;
import com.ema.apigateway.exceptions.BadRequestException;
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

import java.util.*;

@Service
@Slf4j
public class WorkflowService {

    private final UserRepository userRepository;
    private final WorkflowRepository workflowRepository;
    private final WorkflowStepRepository workflowStepRepository;
    private final StepConfigValidator stepConfigValidator;

    public WorkflowService(
        UserRepository userRepository,
        WorkflowRepository workflowRepository,
        WorkflowStepRepository workflowStepRepository,
        StepConfigValidator stepConfigValidator
    ) {
        this.userRepository = userRepository;
        this.workflowRepository = workflowRepository;
        this.workflowStepRepository = workflowStepRepository;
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

        return steps.map(step -> new ViewableWorkflowStep(
            step.getStepOrder(),
            step.getStepType()
        ));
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

    @Transactional
    public List<WorkflowStep> updateWorkflowSteps(UUID userId, UUID workflowId, List<UpdateWorkflowStep> steps) {
        if (steps == null || steps.isEmpty()) {
            throw new BadRequestException(
                "No workflow steps provided for update",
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

        Map<UUID, Integer> finalOrders = new HashMap<>();
        for (WorkflowStep existing : workflowStepRepository.listWorkflowStepsForWorkflow(workflowId)) {
            finalOrders.put(existing.getId(), existing.getStepOrder());
        }

        List<WorkflowStep> originalSteps = new ArrayList<>();

        for (int i = 0; i < steps.size(); i++) {
            UpdateWorkflowStep step = steps.get(i);
            WorkflowStep originalStep = verifyWorkflowStepExists(step.id());

            if(!originalStep.getWorkflowId().equals(workflowId)) {
                throw new NotFoundException(
                    "Workflow step does not belong to the specified workflow",
                    "WORKFLOW_STEP_UPDATE_DENIED"
                );
            }

            String path = "steps[" + i + "].newConfig";
            step.newConfig().ifPresent(
                config -> stepConfigValidator.validate(originalStep.getStepType(), config, path)
            );

            int newOrder = step.newStepOrder().orElse(originalStep.getStepOrder());
            if (newOrder < 0) {
                throw new BadRequestException(
                    "Workflow step order cannot be negative",
                    "INVALID_WORKFLOW_STEP_ORDER"
                );
            }

            finalOrders.put(originalStep.getId(), newOrder);
            originalSteps.add(originalStep);
        }

        if (new HashSet<>(finalOrders.values()).size() != finalOrders.size()) {
            throw new BadRequestException(
                "Workflow step orders must be unique within a workflow",
                "DUPLICATE_WORKFLOW_STEP_ORDER"
            );
        }

        List<WorkflowStep> updatedSteps = new ArrayList<>();

        for (int i = 0; i < steps.size(); i++) {
            UpdateWorkflowStep step = steps.get(i);
            WorkflowStep originalStep = originalSteps.get(i);

            originalStep.setStepOrder(finalOrders.get(originalStep.getId()));
            originalStep.setConfig(step.newConfig().orElse(originalStep.getConfig()));

            updatedSteps.add(originalStep);
        }

        workflowStepRepository.updateMany(updatedSteps, workflowId);

        return updatedSteps;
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

    private WorkflowStep verifyWorkflowStepExists(UUID stepId) {
        Optional<WorkflowStep> stepFound = workflowStepRepository.findWorkflowStepById(stepId);

        if (stepFound.isEmpty()) {
            throw new NotFoundException(
                "No workflow step found with the provided ID",
                "WORKFLOW_STEP_NOT_FOUND"
            );
        }

        return stepFound.get();
    }
}
