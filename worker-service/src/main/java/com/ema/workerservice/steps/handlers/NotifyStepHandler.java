package com.ema.workerservice.steps.handlers;

import com.ema.shared.execution.StepType;
import com.ema.shared.steps.NotifyConfig;
import com.ema.workerservice.steps.domain.StepContext;
import com.ema.workerservice.steps.notify.Notification;
import com.ema.workerservice.steps.notify.Notifier;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class NotifyStepHandler implements StepHandler {
    public static final String DEFAULT_MESSAGE = "Your workflow run has reached its notify step.";

    private final Notifier notifier;

    @Override
    public StepType type() {
        return StepType.NOTIFY;
    }

    @Override
    public void execute(StepContext context) {
        String message = context.configAs(NotifyConfig.class).message();

        notifier.send(new Notification(
            context.workflowId(),
            context.executionId(),
            message == null || message.isBlank() ? DEFAULT_MESSAGE : message
        ));
    }
}
