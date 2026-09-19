package com.ema.apigateway.workflow.services;

import com.ema.apigateway.exceptions.BadRequestException;
import com.ema.apigateway.workflow.dto.CreateWorkflowRequest;
import com.ema.apigateway.workflow.dto.ViewableWorkflow;
import com.ema.apigateway.workflow.dto.ViewableWorkflowStep;
import com.ema.apigateway.workflow.entities.Workflow;
import com.ema.apigateway.workflow.entities.WorkflowStep;
import com.ema.apigateway.workflow.repositories.WorkflowRepository;
import com.ema.apigateway.workflow.repositories.WorkflowStepRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
@Slf4j
public class WorkflowService {

    private final WorkflowRepository workflowRepository;
    private final WorkflowStepRepository workflowStepRepository;

    public WorkflowService(WorkflowRepository workflowRepository, WorkflowStepRepository workflowStepRepository) {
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

    public ViewableWorkflow getWorkflowById(String workflowId) {
        // Retrieve the workflow entity by ID

        // Convert the entity to a viewable format
    }

    public List<ViewableWorkflow> getAllWorkflowsFor(UUID userId) {
        // Retrieve all workflows for the given user ID

        // Convert the entities to a viewable format
    }
}
