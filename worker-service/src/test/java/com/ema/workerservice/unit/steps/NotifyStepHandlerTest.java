package com.ema.workerservice.unit.steps;

import com.ema.shared.execution.StepType;
import com.ema.shared.steps.NotifyConfig;
import com.ema.workerservice.steps.domain.StepContext;
import com.ema.workerservice.steps.handlers.NotifyStepHandler;
import com.ema.workerservice.steps.notify.Notification;
import com.ema.workerservice.steps.notify.Notifier;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class NotifyStepHandlerTest {
    private final UUID workflowId = UUID.randomUUID();
    private final UUID executionId = UUID.randomUUID();
    private final List<Notification> sent = new ArrayList<>();
    private final Notifier notifier = sent::add;
    private final NotifyStepHandler handler = new NotifyStepHandler(notifier);

    @Test
    void should_send_one_notification_with_the_configured_message() {
        handler.execute(context(new NotifyConfig("Your monthly import has finished.")));

        assertThat(sent).containsExactly(
            new Notification(workflowId, executionId, "Your monthly import has finished.")
        );
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = "   ")
    void should_send_the_default_message_when_none_is_configured(String message) {
        handler.execute(context(new NotifyConfig(message)));

        assertThat(sent).containsExactly(
            new Notification(workflowId, executionId, NotifyStepHandler.DEFAULT_MESSAGE)
        );
    }

    private StepContext context(NotifyConfig config) {
        return new StepContext(UUID.randomUUID(), executionId, workflowId, UUID.randomUUID(), StepType.NOTIFY, 1, config, null);
    }
}
