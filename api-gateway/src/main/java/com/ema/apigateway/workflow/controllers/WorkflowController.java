package com.ema.apigateway.workflow.controllers;

import com.ema.apigateway.responses.ApiResponse;
import com.ema.apigateway.responses.SuccessResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/workflows")
@Slf4j
public class WorkflowController {
    @PostMapping("")
    public SuccessResponse<ViewableWorkflow> createWorkflow(CreateWorkflowRequest request) {
        ViewableWorkflow createdWorkflow = workflowService.createdWorkflow(request);

        return ApiResponse.success("Workflow created successfully", createdWorkflow);
    }

    @GetMapping("") // TODO: Sort out pagination and filtering for this endpoint
    public SuccessResponse<List<ViewableWorkflow>> getAllWorkflowsForUser(GetAllWorkflowsRequest request) {
        List<ViewableWorkflow> workflows = workflowService.getAllWorkflowsFor(request.userId());

        return ApiResponse.success("Workflows retrieved successfully", workflows);
    }

    @GetMapping("/{id}")
    public SuccessResponse<ViewableWorkflow> getWorkflowById(@PathVariable String id) {
        ViewableWorkflow workflow = workflowService.getWorkflowById(id);

        return ApiResponse.success("Workflow retrieved successfully", workflow);
    }
}
