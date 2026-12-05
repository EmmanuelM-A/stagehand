package com.ema.workerservice.unit.steps;

import com.ema.shared.execution.StepType;
import com.ema.shared.steps.NotifyConfig;
import com.ema.workerservice.exceptions.StepFailedException;
import com.ema.workerservice.execution.dto.WorkflowExecutionDetails;
import com.ema.workerservice.execution.entities.WorkflowExecution;
import com.ema.workerservice.execution.repositories.WorkflowExecutionRepository;
import com.ema.workerservice.steps.domain.StepContext;
import com.ema.workerservice.steps.handlers.NotifyStepHandler;
import com.ema.workerservice.steps.notify.Notification;
import com.ema.workerservice.steps.notify.Notifier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class NotifyStepHandlerTest {
    private static final String OWNER_EMAIL = "owner@example.com";
    private static final String WORKFLOW_NAME = "Monthly import";

    private final UUID workflowId = UUID.randomUUID();
    private final UUID executionId = UUID.randomUUID();
    private final Notifier notifier = mock(Notifier.class);
    private final WorkflowExecutionRepository workflowExecutionRepository = mock(WorkflowExecutionRepository.class);
    private final WorkflowExecution workflowExecution = mock(WorkflowExecution.class);
    private final NotifyStepHandler handler = new NotifyStepHandler(notifier, workflowExecutionRepository);

    @BeforeEach
    void setUp() {
        when(workflowExecutionRepository.findRunOwner(executionId)).thenReturn(Optional.of(
            new WorkflowExecutionDetails(UUID.randomUUID(), OWNER_EMAIL, WORKFLOW_NAME)
        ));
        when(workflowExecutionRepository.findWorkflowExecutionById(executionId)).thenReturn(Optional.of(workflowExecution));
    }

    @Test
    void should_send_one_notification_with_the_configured_message() {
        handler.execute(context(new NotifyConfig("Your monthly import has finished.")));

        verify(notifier).send(
            new Notification(OWNER_EMAIL, WORKFLOW_NAME, executionId, "Your monthly import has finished.", false)
        );
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = "   ")
    void should_send_the_default_message_when_none_is_configured(String message) {
        handler.execute(context(new NotifyConfig(message)));

        verify(notifier).send(
            new Notification(OWNER_EMAIL, WORKFLOW_NAME, executionId, NotifyStepHandler.DEFAULT_MESSAGE, false)
        );
    }

    @Test
    void should_say_the_run_has_a_report_when_it_has_one() {
        when(workflowExecution.getReportFileId()).thenReturn(UUID.randomUUID());

        handler.execute(context(new NotifyConfig(null)));

        verify(notifier).send(
            new Notification(OWNER_EMAIL, WORKFLOW_NAME, executionId, NotifyStepHandler.DEFAULT_MESSAGE, true)
        );
    }

    @Test
    void should_fail_the_step_without_sending_when_the_run_owner_cannot_be_found() {
        when(workflowExecutionRepository.findRunOwner(executionId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> handler.execute(context(new NotifyConfig(null))))
            .isInstanceOf(StepFailedException.class);
        verify(notifier, never()).send(any());
    }

    private StepContext context(NotifyConfig config) {
        return new StepContext(UUID.randomUUID(), executionId, workflowId, UUID.randomUUID(), StepType.NOTIFY, 1, config, null);
    }
}
