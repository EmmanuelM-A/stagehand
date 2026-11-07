package com.ema.apigateway.workflow.controllers;

import com.ema.apigateway.auth.domain.AuthenticatedUser;
import com.ema.apigateway.execution.dto.ViewableWorkflowExecution;
import com.ema.apigateway.execution.services.ExecutionService;
import com.ema.apigateway.responses.ApiResponse;
import com.ema.apigateway.responses.SuccessResponse;
import com.ema.apigateway.workflow.dto.*;
import com.ema.apigateway.workflow.services.WorkflowService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/workflows")
@Slf4j
public class WorkflowController {
    private final WorkflowService workflowService;
    private final ExecutionService executionService;

    public WorkflowController(
        WorkflowService workflowService,
        ExecutionService executionService
    ) {
        this.workflowService = workflowService;
        this.executionService = executionService;
    }

    @PostMapping("")
    public ResponseEntity<SuccessResponse<ViewableWorkflow>> createWorkflow(
        @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
        @Valid @RequestBody CreateWorkflow body
    ) {
        ViewableWorkflow createdWorkflow = workflowService.createWorkflow(
            body, authenticatedUser.userId()
        );

        return ApiResponse.success(
            HttpStatus.CREATED,
            "Workflow created successfully",
            createdWorkflow
        );
    }

    @GetMapping("/{workflowId}")
    public ResponseEntity<SuccessResponse<ViewableWorkflow>> getWorkflowById(
        @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
        @PathVariable UUID workflowId
    ) {
        ViewableWorkflow workflow = workflowService.getWorkflowById(
            workflowId, authenticatedUser.userId()
        );

        return ApiResponse.success(
            HttpStatus.OK,
            "Workflow retrieved successfully",
            workflow
        );
    }

    @GetMapping("")
    public ResponseEntity<SuccessResponse<Page<ViewableWorkflow>>> listWorkflowsForUser(
        @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
        @PageableDefault(size = 10) Pageable paginate
    ) {
        Page<ViewableWorkflow> workflows = workflowService.getAllWorkflowsForUser(
            authenticatedUser.userId(), paginate
        );

        return ApiResponse.success(
            HttpStatus.OK,
            "Workflows retrieved successfully",
            workflows
        );
    }

    @GetMapping("/{workflowId}/steps")
    public ResponseEntity<SuccessResponse<Page<ViewableWorkflowStep>>> listWorkflowStepsForWorkflow(
        @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
        @PathVariable UUID workflowId,
        @PageableDefault(size = 10) Pageable paginate
    ) {
        Page<ViewableWorkflowStep> steps = workflowService.getStepsForWorkflow(
            workflowId, authenticatedUser.userId(), paginate
        );

        return ApiResponse.success(
            HttpStatus.OK,
            "Workflow steps retrieved successfully",
            steps
        );
    }

    @PatchMapping("/{workflowId}")
    public ResponseEntity<SuccessResponse<ViewableWorkflow>> updateWorkflow(
        @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
        @PathVariable UUID workflowId,
        @Valid @RequestBody UpdateWorkflow body
    ) {
        ViewableWorkflow updatedWorkflow = workflowService.updateWorkflow(
            body, authenticatedUser.userId(), workflowId
        );

        return ApiResponse.success(
            HttpStatus.OK,
            "Workflow updated successfully",
            updatedWorkflow
        );
    }

    @PatchMapping("/{workflowId}/steps")
    public ResponseEntity<SuccessResponse<List<ViewableWorkflowStep>>> updateWorkflowSteps(
        @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
        @PathVariable UUID workflowId,
        @RequestBody @NotEmpty List<@NotNull @Valid UpdateWorkflowStep> body
    ) {
        List<ViewableWorkflowStep> updatedSteps = workflowService.updateWorkflowSteps(
                authenticatedUser.userId(), workflowId, body
            )
            .stream()
            .map(step -> new ViewableWorkflowStep(step.getStepOrder(), step.getStepType()))
            .toList();

        return ApiResponse.success(
            HttpStatus.OK,
            "Workflow steps updated successfully",
            updatedSteps
        );
    }

    @DeleteMapping("/{workflowId}")
    public ResponseEntity<SuccessResponse<Void>> deleteWorkflow(
        @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
        @PathVariable UUID workflowId
    ) {
        workflowService.deleteWorkflow(workflowId, authenticatedUser.userId());

        return ApiResponse.success(
            HttpStatus.NO_CONTENT,
            "Workflow deleted successfully"
        );
    }

    // /////////////////////// Workflow Execution Endpoints ///////////////////////

    @PostMapping("/{workflowId}/executions")
    public ResponseEntity<SuccessResponse<ViewableWorkflowExecution>> startExecution(
        @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
        @PathVariable UUID workflowId
    ) {
        ViewableWorkflowExecution execution = executionService.startExecution(
            workflowId, authenticatedUser.userId()
        );

        return ApiResponse.success(
            HttpStatus.CREATED,
            "Workflow execution started successfully",
            execution
        );
    }

    @GetMapping("/{workflowId}/executions")
    public ResponseEntity<SuccessResponse<Page<ViewableWorkflowExecution>>> listExecutions(
        @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
        @PathVariable UUID workflowId,
        @PageableDefault(size = 10) Pageable paginate
    ) {
        Page<ViewableWorkflowExecution> executions = executionService.listExecutions(
            workflowId, authenticatedUser.userId(), paginate
        );

        return ApiResponse.success(
            HttpStatus.OK,
            "Workflow executions retrieved successfully",
            executions
        );
    }
}
