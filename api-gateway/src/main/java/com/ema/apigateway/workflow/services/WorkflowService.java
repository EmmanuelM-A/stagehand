package com.ema.apigateway.workflow.services;

import com.ema.apigateway.auth.entities.User;
import com.ema.apigateway.auth.repositories.UserRepository;
import com.ema.apigateway.exceptions.BadRequestException;
import com.ema.apigateway.exceptions.NotFoundException;
import com.ema.apigateway.workflow.dto.*;
import com.ema.apigateway.workflow.entities.Workflow;
import com.ema.apigateway.workflow.entities.WorkflowStep;
import com.ema.apigateway.workflow.repositories.WorkflowRepository;
import com.ema.apigateway.workflow.repositories.WorkflowStepRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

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

    @Transactional
    public ViewableWorkflow createWorkflow(CreateWorkflowRequest request) {
        if (request == null) {
            throw new BadRequestException(
                "No workflow data provided",
                "CREATE_WORKFLOW_ERROR"
            );
        }

        if (request.steps().isEmpty()) {
            throw new BadRequestException(
                "No steps provided",
                "CREATE_WORKFLOW_ERROR"
            );
        }

        Workflow workflow = new Workflow(request.userId(), request.name());

        List<WorkflowStep> steps = new ArrayList<>();

        for(int i = 0; i < request.steps().size(); i++) {
            var stepRequest = request.steps().get(i);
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
            )).toList()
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

        Workflow workflowFound = workflowRepository.findWorkflowById(workflowId, userId);

        List<WorkflowStep> steps = workflowStepRepository.findWorkflowStepsForWorkflow(workflowId, Pageable.unpaged());

        return new ViewableWorkflow(
            workflowFound.getUserId(),
            workflowFound.getName(),
            workflowFound.getCreatedAt(),
            workflowFound.getVersion(),
            steps.stream().map(step -> new ViewableWorkflowStep(
                step.getStepOrder(),
                step.getStepType()
            )).toList()
        );
    }

    // NOTE: endpoint /users/{userId}/workflows
    public List<ViewableWorkflow> getAllWorkflowsFor(UUID userId, Pageable pageable) {
        Optional<User> userFound = userRepository.findUserById(userId);

        if (userFound.isEmpty()) {
            throw new NotFoundException(
                "No user found with the provided ID",
                "USER_NOT_FOUND"
            );
        }

        List<Workflow> workflows = workflowRepository.listWorkflowsForUser(userId, pageable);

        return workflows.stream().map(workflow -> {
            return new ViewableWorkflow(
                workflow.getUserId(),
                workflow.getName(),
                workflow.getCreatedAt(),
                workflow.getVersion(),
                new ArrayList<>() // Workflow steps are fetched separately as needed
            );
        }).toList();
    }

    // NOTE: endpoint /workflows/{workflowId}/steps
    public List<ViewableWorkflowStep> getStepsForWorkflow(UUID workflowId, UUID userId, Pageable pageable) {
        Workflow workflowFound = workflowRepository.findWorkflowById(workflowId, userId);

        if (workflowFound == null) {
            throw new NotFoundException(
                "No workflow found with the provided ID",
                "WORKFLOW_NOT_FOUND"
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

        Workflow workflowFound = workflowRepository.findWorkflowById(request.workflowId(), request.owner());

        if (request.newName().isPresent()) {
            workflowFound.setName(request.newName().get());
        }

        if (request.newVersion().isPresent()) {
            workflowFound.setVersion(request.newVersion().get());
        }

        Workflow updatedWorkflow = workflowRepository.updateWorkflow(
            workflowFound,
            request.workflowId(),
            request.owner()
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

        Workflow workflowFound = workflowRepository.findWorkflowById(workflowId, owner);

        List<WorkflowStep> updatedSteps = new ArrayList<>();

        for(UpdateWorkflowStep step : steps) {
            WorkflowStep originalStep = workflowStepRepository.findWorkflowStepById(step.id());

            updatedSteps.add(new WorkflowStep(
                step.id(),
                step.newStepOrder().orElse(originalStep.getStepOrder()),
                originalStep.getStepType(),
                step.newConfig().orElse(originalStep.getConfig())
            ));
        }

        workflowStepRepository.updateMany(updatedSteps);
        return updatedSteps;
    }

    @Transactional
    // NOTE: endpoint DELETE /workflows/{workflowId}
    public void deleteWorkflow(UUID workflowId, UUID userId) {
        // The delete operation validates the workflow existence and user ownership before deletion
        workflowRepository.deleteWorkflow(workflowId, userId);
    }
}
