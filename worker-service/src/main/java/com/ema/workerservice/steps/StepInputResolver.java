package com.ema.workerservice.steps;

import com.ema.shared.execution.StepType;
import com.ema.workerservice.exceptions.StepFailedException;
import com.ema.workerservice.files.entities.FileMetadata;
import com.ema.workerservice.files.repositories.FileMetadataRepository;
import com.ema.workerservice.steps.domain.StepContext;
import com.ema.workerservice.steps.entities.WorkflowStep;
import com.ema.workerservice.steps.repositories.WorkflowStepRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
@RequiredArgsConstructor
public class StepInputResolver {
    private final WorkflowStepRepository workflowStepRepository;
    private final FileMetadataRepository fileMetadataRepository;

    public static String transformOutputKey(UUID executionId, int stepOrder) {
        return String.format("executions/%s/step-%d.csv", executionId, stepOrder);
    }

    public static String reportKey(UUID executionId) {
        return String.format("executions/%s/report.csv", executionId);
    }

    public String inputKeyFor(StepContext context) {
        WorkflowStep previousTransform = null;

        for (WorkflowStep step : workflowStepRepository.listWorkflowStepsForExecution(context.executionId())) {
            if (step.getStepType() != StepType.TRANSFORM || step.getStepOrder() >= context.stepOrder()) continue;

            if (previousTransform == null || step.getStepOrder() > previousTransform.getStepOrder()) {
                previousTransform = step;
            }
        }

        if (previousTransform != null) {
            return transformOutputKey(context.executionId(), previousTransform.getStepOrder());
        }

        if (context.inputFileId() == null) {
            throw new StepFailedException(
                "No input file was provided for this run",
                "STEP_INPUT_MISSING"
            );
        }

        return fileMetadataRepository.findFileById(context.inputFileId())
            .map(FileMetadata::getStorageKey)
            .orElseThrow(() -> new StepFailedException(
                "The input file for this step could not be found in storage",
                "STEP_INPUT_NOT_FOUND"
            ));
    }
}
