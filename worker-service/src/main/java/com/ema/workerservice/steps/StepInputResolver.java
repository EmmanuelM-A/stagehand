package com.ema.workerservice.steps;

import com.ema.shared.execution.StepType;
import com.ema.workerservice.exceptions.NotFoundException;
import com.ema.workerservice.exceptions.StepFailedException;
import com.ema.workerservice.files.entities.FileMetadata;
import com.ema.workerservice.files.repositories.FileMetadataRepository;
import com.ema.workerservice.steps.domain.StepContext;
import com.ema.workerservice.steps.entities.WorkflowStep;
import com.ema.workerservice.steps.repositories.WorkflowStepRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;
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
        List<WorkflowStep> workflowSteps = workflowStepRepository.listWorkflowStepsForWorkflow(context.workflowId());

        WorkflowStep workflowStep = null;

        for (WorkflowStep step : workflowSteps) {
            if (step.getStepType() != StepType.TRANSFORM || step.getStepOrder() >= context.stepOrder()) continue;

            if (workflowStep == null) {
                workflowStep = step;
                continue;
            }

            if (step.getStepOrder() > workflowStep.getStepOrder()) workflowStep = step;
        }

        if (workflowStep == null) {
            WorkflowStep currentStep = verifyWorkflowStepExists(context.stepId());
            return transformOutputKey(context.executionId(), currentStep.getStepOrder());
        }

        if(context.inputFileId() == null) {
            throw new StepFailedException(
                "No input file was provided for this run",
                "STEP_INPUT_MISSING"
            );
        }

        Optional<String> storageKey = fileMetadataRepository.findFileById(context.inputFileId())
            .map(FileMetadata::getStorageKey);

        if(storageKey.isEmpty()) {
            throw new StepFailedException(
                "The input file for this step could not be found in storage",
                "STEP_INPUT_NOT_FOUND"
            );
        }

        return storageKey.get();
    }

    private WorkflowStep verifyWorkflowStepExists(UUID workflowStepId) {
        Optional<WorkflowStep> workflowStep = workflowStepRepository.findWorkflowStepById(workflowStepId);

        if (workflowStep.isEmpty()) {
            throw new NotFoundException(
                "The workflow step with the provided ID does not exist",
                "WORKFLOW_STEP_NOT_FOUND"
            );
        }

        return workflowStep.get();
    }
}
