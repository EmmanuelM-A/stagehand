package com.ema.apigateway.execution.controllers;

import com.ema.apigateway.auth.domain.AuthenticatedUser;
import com.ema.apigateway.execution.dto.ViewableJobExecution;
import com.ema.apigateway.execution.dto.ViewableWorkflowExecution;
import com.ema.apigateway.execution.services.ExecutionService;
import com.ema.apigateway.execution.services.ExecutionStreamService;
import com.ema.apigateway.responses.ApiResponse;
import com.ema.apigateway.responses.SuccessResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/executions")
public class ExecutionController {
    private final ExecutionService executionService;
    private final ExecutionStreamService executionStreamService;

    public ExecutionController(ExecutionService executionService, ExecutionStreamService executionStreamService) {
        this.executionService = executionService;
        this.executionStreamService = executionStreamService;
    }

    @GetMapping("/{executionId}")
    public ResponseEntity<SuccessResponse<ViewableWorkflowExecution>> getExecution(
        @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
        @PathVariable UUID executionId
    ) {
        ViewableWorkflowExecution execution = executionService.getExecution(
            executionId, authenticatedUser.userId()
        );

        return ApiResponse.success(
            HttpStatus.OK,
            "Workflow execution retrieved successfully",
            execution
        );
    }

    @GetMapping("/{executionId}/jobs")
    public ResponseEntity<SuccessResponse<Page<ViewableJobExecution>>> listJobExecutions(
        @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
        @PathVariable UUID executionId,
        @PageableDefault(size = 10) Pageable paginate
    ) {
        Page<ViewableJobExecution> jobExecutions = executionService.listJobsForExecution(
            executionId, authenticatedUser.userId(), paginate
        );

        return ApiResponse.success(
            HttpStatus.OK,
            "Job executions retrieved successfully",
            jobExecutions
        );
    }

    @GetMapping(value = "/{executionId}/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamExecution(
        @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
        @PathVariable UUID executionId
    ) {
        return executionStreamService.subscribe(executionId, authenticatedUser.userId());
    }

    @PostMapping("/{executionId}/cancel")
    public ResponseEntity<SuccessResponse<ViewableWorkflowExecution>> cancelExecution(
        @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
        @PathVariable UUID executionId
    ) {
        ViewableWorkflowExecution cancelledExecution = executionService.cancelExecution(
            executionId, authenticatedUser.userId()
        );

        return ApiResponse.success(
            HttpStatus.OK,
            "Workflow execution cancelled successfully",
            cancelledExecution
        );
    }

    @PostMapping("/{executionId}/retry")
    public ResponseEntity<SuccessResponse<ViewableWorkflowExecution>> retryExecution(
        @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
        @PathVariable UUID executionId
    ) {
        ViewableWorkflowExecution retriedExecution = executionService.retryExecution(
            executionId, authenticatedUser.userId()
        );

        return ApiResponse.success(
            HttpStatus.OK,
            "Workflow execution retried successfully",
            retriedExecution
        );
    }
}
