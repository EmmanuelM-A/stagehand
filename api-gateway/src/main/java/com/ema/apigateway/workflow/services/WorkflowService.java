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

    public WorkflowService(
        UserRepository userRepository,
        WorkflowRepository workflowRepository,
        WorkflowStepRepository workflowStepRepository
    ) {
        this.userRepository = userRepository;
        this.workflowRepository = workflowRepository;
        this.workflowStepRepository = workflowStepRepository;
    }

    // TODO: Test repository methods for workflow steps and workflows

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

        verifyUserExists(userId);

        Workflow workflow = new Workflow(userId, data.name());

        List<WorkflowStep> steps = new ArrayList<>();

        for(int i = 0; i < data.steps().size(); i++) {
            var stepRequest = data.steps().get(i);
            WorkflowStep step = new WorkflowStep(
                workflow.getId(),
                i,
                stepRequest.stepType(),
                stepRequest.config()
            );
            steps.add(step);
        }

        Workflow savedWorkflow = workflowRepository.create(workflow);

        int stepsSaved = workflowStepRepository.createMany(steps);

        log.debug("The workflow '{}' has been created with {} steps", savedWorkflow.getName(), stepsSaved);

        return new ViewableWorkflow(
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

        if (data.newVersion().isPresent()) {
            workflow.setVersion(data.newVersion().get());
        }

        Workflow updatedWorkflow = workflowRepository.updateWorkflow(
            workflow, userId
        );

        return new ViewableWorkflow(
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

        verifyWorkflowExists(workflowId);

        List<WorkflowStep> updatedSteps = new ArrayList<>();

        for(UpdateWorkflowStep step : steps) {
            Optional<WorkflowStep> stepFound = workflowStepRepository.findWorkflowStepById(step.id());

            if (stepFound.isEmpty()) {
                throw new NotFoundException(
                    "No workflow step found with the provided ID",
                    "WORKFLOW_STEP_NOT_FOUND"
                );
            }

            WorkflowStep originalStep = stepFound.get();

            // Update fields TODO: Comeback to this!
            originalStep.setStepOrder(step.newStepOrder().orElse(originalStep.getStepOrder()));
            originalStep.setConfig(step.newConfig().orElse(originalStep.getConfig()));

            updatedSteps.add(originalStep);
        }

        if(updatedSteps.isEmpty()) {
            log.warn("No workflow steps found to update");
            return List.of();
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
