package com.ema.apigateway.workflow.dto;

public record UpdateWorkflow(
    String newName,
    int newVersion
) {}
