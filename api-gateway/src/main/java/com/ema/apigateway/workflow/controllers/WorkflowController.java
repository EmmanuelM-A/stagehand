package com.ema.apigateway.workflow.controllers;

import com.ema.apigateway.auth.domain.AuthenticatedUser;
import com.ema.apigateway.execution.dto.StartExecution;
import com.ema.apigateway.execution.dto.ViewableWorkflowExecution;
import com.ema.apigateway.execution.services.ExecutionService;
import com.ema.apigateway.responses.ApiResponse;
import com.ema.apigateway.responses.SuccessResponse;
import com.ema.apigateway.workflow.dto.*;
import com.ema.apigateway.workflow.services.WorkflowService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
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
@RequiredArgsConstructor
public class WorkflowController {
    private final WorkflowService workflowService;
    private final ExecutionService executionService;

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

    @GetMapping("/{workflowId}/all-steps")
    public ResponseEntity<SuccessResponse<List<ViewableWorkflowStep>>> listAllWorkflowStepsForWorkflow(
        @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
        @PathVariable UUID workflowId
    ) {
        List<ViewableWorkflowStep> steps = workflowService.getAllStepsForWorkflow(
            workflowId, authenticatedUser.userId()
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

    @PutMapping("/{workflowId}/steps")
    public ResponseEntity<SuccessResponse<List<ViewableWorkflowStep>>> replaceWorkflowSteps(
        @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
        @PathVariable UUID workflowId,
        @Valid @RequestBody ReplaceWorkflowSteps body
    ) {
        List<ViewableWorkflowStep> steps = workflowService.replaceWorkflowSteps(
            authenticatedUser.userId(), workflowId, body
        )
        .stream()
        .map(ViewableWorkflowStep::toViewable)
        .toList();

        return ApiResponse.success(
            HttpStatus.OK,
            "Workflow steps updated successfully",
            steps
        );
    }

    @DeleteMapping("/{workflowId}")
    public ResponseEntity<Void> deleteWorkflow(
        @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
        @PathVariable UUID workflowId
    ) {
        workflowService.deleteWorkflow(workflowId, authenticatedUser.userId());

        return ResponseEntity.noContent().build();
    }

    // /////////////////////// Workflow Execution Endpoints ///////////////////////

    @PostMapping("/{workflowId}/executions")
    public ResponseEntity<SuccessResponse<ViewableWorkflowExecution>> startExecution(
        @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
        @PathVariable UUID workflowId,
        @RequestBody(required = false) StartExecution body
    ) {
        ViewableWorkflowExecution execution = executionService.startExecution(
            workflowId, authenticatedUser.userId(), body == null ? null : body.fileId()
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
