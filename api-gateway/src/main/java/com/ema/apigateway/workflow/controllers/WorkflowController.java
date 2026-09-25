package com.ema.apigateway.workflow.controllers;

import com.ema.apigateway.auth.domain.AuthenticatedUser;
import com.ema.apigateway.responses.ApiResponse;
import com.ema.apigateway.responses.SuccessResponse;
import com.ema.apigateway.workflow.dto.*;
import com.ema.apigateway.workflow.entities.WorkflowStep;
import com.ema.apigateway.workflow.services.WorkflowService;
import jakarta.validation.Valid;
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

    public WorkflowController(WorkflowService workflowService) {
        this.workflowService = workflowService;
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
        @PathVariable String workflowId
    ) {
        ViewableWorkflow workflow = workflowService.getWorkflowById(
            UUID.fromString(workflowId), authenticatedUser.userId()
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
        @PathVariable String workflowId,
        @PageableDefault(size = 10) Pageable paginate
    ) {
        Page<ViewableWorkflowStep> steps = workflowService.getStepsForWorkflow(
            UUID.fromString(workflowId), authenticatedUser.userId(), paginate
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
        @PathVariable String workflowId,
        @Valid @RequestBody UpdateWorkflow body
    ) {
        ViewableWorkflow updatedWorkflow = workflowService.updateWorkflow(
            body, authenticatedUser.userId(), UUID.fromString(workflowId)
        );

        return ApiResponse.success(
            HttpStatus.OK,
            "Workflow updated successfully",
            updatedWorkflow
        );
    }

    @PatchMapping("/{workflowId}/steps")
    public ResponseEntity<SuccessResponse<List<WorkflowStep>>> updateWorkflowSteps(
        @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
        @PathVariable String workflowId,
        @Valid @RequestBody List<UpdateWorkflowStep> body
    ) {
        List<WorkflowStep> updatedSteps = workflowService.updateWorkflowSteps(
            authenticatedUser.userId(), UUID.fromString(workflowId), body
        );

        return ApiResponse.success(
            HttpStatus.OK,
            "Workflow steps updated successfully",
            updatedSteps
        );
    }

    @DeleteMapping("/{workflowId}")
    public ResponseEntity<SuccessResponse<Void>> deleteWorkflow(
        @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
        @PathVariable String workflowId
    ) {
        workflowService.deleteWorkflow(UUID.fromString(workflowId), authenticatedUser.userId());

        return ApiResponse.success(
            HttpStatus.NO_CONTENT,
            "Workflow deleted successfully"
        );
    }

}
