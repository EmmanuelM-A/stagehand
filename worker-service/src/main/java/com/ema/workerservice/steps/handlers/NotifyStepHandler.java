package com.ema.workerservice.steps.handlers;

import com.ema.shared.execution.StepType;
import com.ema.shared.steps.NotifyConfig;
import com.ema.workerservice.config.settings.NotificationSettings;
import com.ema.workerservice.exceptions.StepFailedException;
import com.ema.workerservice.execution.dto.WorkflowExecutionDetails;
import com.ema.workerservice.execution.entities.WorkflowExecution;
import com.ema.workerservice.execution.repositories.WorkflowExecutionRepository;
import com.ema.workerservice.steps.domain.StepContext;
import com.ema.workerservice.steps.notify.Notification;
import com.ema.workerservice.steps.notify.Notifier;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
@RequiredArgsConstructor
public class NotifyStepHandler implements StepHandler {
    public static final String DEFAULT_MESSAGE = "Your workflow run has reached its notify step.";

    private final Notifier notifier;
    private final WorkflowExecutionRepository workflowExecutionRepository;
    private final NotificationSettings notificationSettings;

    @Override
    public StepType type() {
        return StepType.NOTIFY;
    }

    @Override
    public void execute(StepContext context) {
        String message = context.configAs(NotifyConfig.class).message();

        WorkflowExecutionDetails details = workflowExecutionRepository.findRunOwner(context.executionId())
            .orElseThrow(() -> new StepFailedException(
                "The workflow execution's owner could not be found", "WORKFLOW_EXECUTION_OWNER_NOT_FOUND"
            ));

        UUID reportFileId = workflowExecutionRepository.findWorkflowExecutionById(context.executionId())
            .map(WorkflowExecution::getReportFileId)
            .orElse(null);

        notifier.send(new Notification(
            details.ownerEmail(),
            details.workflowName(),
            context.executionId(),
            message == null || message.isBlank() ? DEFAULT_MESSAGE : message,
            reportFileId == null ? null : reportLink(reportFileId)
        ));
    }

    private String reportLink(UUID reportFileId) {
        return notificationSettings.gatewayBaseUrl() + "/api/v1/files/" + reportFileId + "/download";
    }
}
