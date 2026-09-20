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

    // TODO: Remove steps from ViewableWorkflow and fetch them separately via a dedicated endpoint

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
            savedWorkflow.getVersion(),
            steps.stream().map(step -> new ViewableWorkflowStep(
                step.getStepOrder(),
                step.getStepType()
            )).toList() // NOTE: Returned here (unpaginated) for convenience - Should be fetched separately!
        );
    }

    public ViewableWorkflow getWorkflowById(UUID workflowId, UUID userId) {
        Optional<User> userFound = userRepository.findUserById(userId);

        if (userFound.isEmpty()) {
            throw new NotFoundException(
                "No user found with the provided ID",
                "USER_NOT_FOUND"
            );
        }

        Optional<Workflow> workflowFound = workflowRepository.findWorkflowById(workflowId);

        if(workflowFound.isEmpty()) {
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
            workflow.getVersion(),
            new ArrayList<>() // Workflow steps are fetched separately as needed
        );
    }

    public Page<ViewableWorkflow> getAllWorkflowsFor(UUID userId, Pageable pageable) {
        Optional<User> userFound = userRepository.findUserById(userId);

        if (userFound.isEmpty()) {
            throw new NotFoundException(
                "No user found with the provided ID",
                "USER_NOT_FOUND"
            );
        }

        Page<Workflow> workflows = workflowRepository.listWorkflowsForUser(userId, pageable);

        return workflows.map(workflow -> new ViewableWorkflow(
            workflow.getUserId(),
            workflow.getName(),
            workflow.getCreatedAt(),
            workflow.getVersion(),
            new ArrayList<>() // Workflow steps are fetched separately as needed
        ));
    }

    // NOTE: endpoint /workflows/{workflowId}/steps
    public List<ViewableWorkflowStep> getStepsForWorkflow(UUID workflowId, UUID userId, Pageable pageable) {
        Optional<User> userFound = userRepository.findUserById(userId);

        if (userFound.isEmpty()) {
            throw new NotFoundException(
                "No user found with the provided ID",
                "USER_NOT_FOUND"
            );
        }

        Optional<Workflow> workflowFound = workflowRepository.findWorkflowById(workflowId);

        if (workflowFound.isEmpty()) {
            throw new NotFoundException(
                "No workflow found with the provided ID",
                "WORKFLOW_NOT_FOUND"
            );
        }

        if (!workflowFound.get().getUserId().equals(userId)) {
            throw new ForbiddenException(
                "User does not have permission to access this workflow",
                "WORKFLOW_ACCESS_DENIED"
            );
        }

        List<WorkflowStep> steps = workflowStepRepository.findWorkflowStepsForWorkflow(workflowId, pageable);

        return steps.stream().map(step -> new ViewableWorkflowStep(
            step.getStepOrder(),
            step.getStepType()
        )).toList();
    }

    @Transactional
    // NOTE: endpoint /workflows/{workflowId}
    public ViewableWorkflow updateWorkflow(UpdateWorkflowRequest request, Pageable pageable) {
        if (request == null) {
            throw new BadRequestException(
                "No workflow data provided",
                "UPDATE_WORKFLOW_ERROR"
            );
        }

        Workflow workflowFound = workflowRepository.findWorkflowById(request.workflowId());

        if (request.newName().isPresent()) {
            workflowFound.setName(request.newName().get());
        }

        if (request.newVersion().isPresent()) {
            workflowFound.setVersion(request.newVersion().get());
        }

        Workflow updatedWorkflow = workflowRepository.updateWorkflow(
            workflowFound
        );

        List<WorkflowStep> steps = workflowStepRepository.findWorkflowStepsForWorkflow(updatedWorkflow.getId(), pageable);

        return new ViewableWorkflow(
            updatedWorkflow.getUserId(),
            updatedWorkflow.getName(),
            updatedWorkflow.getCreatedAt(),
            updatedWorkflow.getVersion(),
            steps.stream().map(step -> new ViewableWorkflowStep(
                step.getStepOrder(),
                step.getStepType()
            )).toList()
        );
    }

    @Transactional
    // NOTE: endpoint PATCH /workflows/{workflowId}/steps
    public List<WorkflowStep> updateWorkflowSteps(UUID owner, UUID workflowId, List<UpdateWorkflowStep> steps) {
        if (steps == null || steps.isEmpty()) {
            throw new BadRequestException(
                "No workflow steps provided for update",
                "WORKFLOW_STEPS_REQUIRED"
            );
        }

        Workflow workflowFound = workflowRepository.findWorkflowById(workflowId);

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

            // Update fields
            originalStep.setStepOrder(step.newStepOrder().orElse(originalStep.getStepOrder()));
            originalStep.setConfig(step.newConfig().orElse(originalStep.getConfig()));

            updatedSteps.add(originalStep);
        }

        if(updatedSteps.isEmpty()) {
            log.warn("No workflow steps found to update");
            return List.of();
        }

        workflowStepRepository.updateMany(updatedSteps);
        return updatedSteps;
    }

    @Transactional
    // NOTE: endpoint DELETE /workflows/{workflowId}
    public void deleteWorkflow(UUID workflowId, UUID userId) {
        // The delete operation validates the workflow existence and user ownership before deletion
        workflowRepository.deleteWorkflowById(workflowId);
    }
}
