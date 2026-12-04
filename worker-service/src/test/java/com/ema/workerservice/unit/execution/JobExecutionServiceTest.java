package com.ema.workerservice.unit.execution;

import com.ema.shared.execution.JobExecutionStatus;
import com.ema.shared.execution.StepType;
import com.ema.shared.execution.WorkflowExecutionStatus;
import com.ema.shared.messaging.JobMessage;
import com.ema.shared.steps.ValidateConfig;
import com.ema.workerservice.exceptions.NotFoundException;
import com.ema.workerservice.exceptions.StepFailedException;
import com.ema.workerservice.execution.dto.UpdateJobExecution;
import com.ema.workerservice.execution.entities.JobExecution;
import com.ema.workerservice.execution.entities.WorkflowExecution;
import com.ema.workerservice.execution.messaging.ExecutionEventPublisher;
import com.ema.workerservice.execution.messaging.JobPublisher;
import com.ema.workerservice.execution.repositories.JobExecutionRepository;
import com.ema.workerservice.execution.repositories.WorkflowExecutionRepository;
import com.ema.workerservice.execution.services.JobExecutionService;
import com.ema.workerservice.steps.domain.StepContext;
import com.ema.workerservice.steps.entities.WorkflowStep;
import com.ema.workerservice.steps.handlers.StepHandler;
import com.ema.workerservice.steps.handlers.StepHandlerRegistry;
import com.ema.workerservice.steps.notify.Notifier;
import com.ema.workerservice.steps.repositories.WorkflowStepRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.quality.Strictness;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

@ExtendWith(MockitoExtension.class)
class JobExecutionServiceTest {
    private static final int STEP_ORDER = 1;

    private final UUID workflowExecutionId = UUID.randomUUID();
    private final UUID workflowId = UUID.randomUUID();
    private final UUID stepId = UUID.randomUUID();
    private final JobMessage message = new JobMessage(UUID.randomUUID(), workflowExecutionId, stepId);
    private final UUID jobExecutionId = message.jobExecutionId();

    @Mock
    private JobExecutionRepository jobExecutionRepository;

    @Mock
    private WorkflowExecutionRepository workflowExecutionRepository;

    @Mock
    private WorkflowStepRepository workflowStepRepository;

    @Mock
    private StepHandler handler;

    @Mock
    private JobPublisher jobPublisher;

    @Mock
    private PlatformTransactionManager transactionManager;

    @Mock
    private ExecutionEventPublisher executionEventPublisher;

    @Mock
    private Notifier notifier;

    private JobExecutionService jobExecutionService;

    @BeforeEach
    void setUp() {
        lenient().when(handler.type()).thenReturn(StepType.VALIDATE);

        // A real TransactionTemplate over a mocked manager so the transaction callbacks actually run.
        jobExecutionService = new JobExecutionService(
            jobExecutionRepository,
            workflowExecutionRepository,
            workflowStepRepository,
            new StepHandlerRegistry(List.of(handler)),
            jobPublisher,
            new TransactionTemplate(transactionManager),
            JsonMapper.builder().build(),
            executionEventPublisher,
            notifier
        );
    }

    @Test
    void should_mark_the_job_running_run_its_handler_then_mark_it_completed() {
        givenJobExecution(JobExecutionStatus.PENDING, 0);
        givenWorkflowExecution(WorkflowExecutionStatus.RUNNING);
        givenStep("{\"columns\":[\"id\"]}");
        givenNoNextJob();

        jobExecutionService.process(message);

        InOrder order = inOrder(jobExecutionRepository, handler);
        order.verify(jobExecutionRepository).updateJobExecution(
            jobExecutionId, new UpdateJobExecution(JobExecutionStatus.RUNNING, null, null)
        );
        order.verify(handler).execute(any());
        order.verify(jobExecutionRepository).updateJobExecution(
            jobExecutionId, new UpdateJobExecution(JobExecutionStatus.COMPLETED, null, null)
        );
    }

    @Test
    void should_pass_the_step_details_and_parsed_config_to_the_handler() {
        givenJobExecution(JobExecutionStatus.PENDING, 0);
        givenWorkflowExecution(WorkflowExecutionStatus.RUNNING);
        givenStep("{\"requiredColumns\":[\"id\"],\"maxRows\":10}");
        givenNoNextJob();

        jobExecutionService.process(message);

        ArgumentCaptor<StepContext> context = ArgumentCaptor.forClass(StepContext.class);
        verify(handler).execute(context.capture());
        assertThat(context.getValue().jobExecutionId()).isEqualTo(jobExecutionId);
        assertThat(context.getValue().executionId()).isEqualTo(workflowExecutionId);
        assertThat(context.getValue().workflowId()).isEqualTo(workflowId);
        assertThat(context.getValue().stepId()).isEqualTo(stepId);
        assertThat(context.getValue().stepType()).isEqualTo(StepType.VALIDATE);
        assertThat(context.getValue().stepOrder()).isEqualTo(STEP_ORDER);
        assertThat(context.getValue().configAs(ValidateConfig.class))
            .isEqualTo(new ValidateConfig(List.of("id"), List.of(), 10));
    }

    @Test
    void should_pass_the_default_config_when_the_step_has_none() {
        givenJobExecution(JobExecutionStatus.PENDING, 0);
        givenWorkflowExecution(WorkflowExecutionStatus.RUNNING);
        givenStep(null);
        givenNoNextJob();

        jobExecutionService.process(message);

        ArgumentCaptor<StepContext> context = ArgumentCaptor.forClass(StepContext.class);
        verify(handler).execute(context.capture());
        assertThat(context.getValue().configAs(ValidateConfig.class)).isEqualTo(new ValidateConfig(null, null, null));
    }

    @Test
    void should_fail_the_step_without_running_it_when_its_config_cannot_be_read() {
        givenJobExecution(JobExecutionStatus.PENDING, 0);
        givenWorkflowExecution(WorkflowExecutionStatus.RUNNING);
        givenStep("{\"maxRows\":\"ten\"}");

        assertThatThrownBy(() -> jobExecutionService.process(message)).isInstanceOf(StepFailedException.class);

        verify(handler, never()).execute(any());
        verify(jobExecutionRepository, never()).updateJobExecution(
            jobExecutionId, new UpdateJobExecution(JobExecutionStatus.RUNNING, null, null)
        );
    }

    @Test
    void should_publish_the_next_job_and_leave_the_run_running_when_another_step_follows() {
        givenJobExecution(JobExecutionStatus.PENDING, 0);
        givenWorkflowExecution(WorkflowExecutionStatus.RUNNING);
        givenStep(null);
        JobExecution next = new JobExecution(workflowExecutionId, UUID.randomUUID());
        when(jobExecutionRepository.findNextJobExecution(workflowExecutionId, STEP_ORDER)).thenReturn(Optional.of(next));

        jobExecutionService.process(message);

        verify(jobPublisher).publish(new JobMessage(next.getId(), workflowExecutionId, next.getStepId()));
        verify(workflowExecutionRepository, never()).transitionStatus(any(), any(), any());
    }

    @Test
    void should_complete_the_run_without_publishing_when_the_last_step_finishes() {
        givenJobExecution(JobExecutionStatus.PENDING, 0);
        givenWorkflowExecution(WorkflowExecutionStatus.RUNNING);
        givenStep(null);
        givenNoNextJob();

        jobExecutionService.process(message);

        verify(workflowExecutionRepository).transitionStatus(
            workflowExecutionId, WorkflowExecutionStatus.RUNNING, WorkflowExecutionStatus.COMPLETED
        );
        verify(jobPublisher, never()).publish(any());
    }

    @Test
    void should_cancel_the_job_without_running_it_when_the_run_is_cancelled() {
        givenJobExecution(JobExecutionStatus.PENDING, 0);
        givenWorkflowExecution(WorkflowExecutionStatus.CANCELLED);

        jobExecutionService.process(message);

        verify(jobExecutionRepository).updateJobExecution(
            jobExecutionId, new UpdateJobExecution(JobExecutionStatus.CANCELLED, null, null)
        );
        verify(handler, never()).execute(any());
        verify(jobPublisher, never()).publish(any());
    }

    @Test
    void should_not_queue_the_next_step_when_the_run_is_cancelled_while_the_step_runs() {
        givenJobExecution(JobExecutionStatus.PENDING, 0);
        WorkflowExecution running = workflowExecution(WorkflowExecutionStatus.RUNNING);
        WorkflowExecution cancelled = workflowExecution(WorkflowExecutionStatus.CANCELLED);
        when(workflowExecutionRepository.findWorkflowExecutionById(workflowExecutionId))
            .thenReturn(Optional.of(running), Optional.of(cancelled));
        givenStep(null);

        jobExecutionService.process(message);

        verify(jobExecutionRepository).updateJobExecution(
            jobExecutionId, new UpdateJobExecution(JobExecutionStatus.COMPLETED, null, null)
        );
        verify(jobExecutionRepository, never()).findNextJobExecution(any(), anyInt());
        verify(workflowExecutionRepository, never()).transitionStatus(any(), any(), any());
        verify(jobPublisher, never()).publish(any());
    }

    @Test
    void should_leave_the_job_running_and_publish_nothing_when_the_handler_throws() {
        givenJobExecution(JobExecutionStatus.PENDING, 0);
        givenWorkflowExecution(WorkflowExecutionStatus.RUNNING);
        givenStep(null);
        doThrow(new IllegalStateException("boom")).when(handler).execute(any());

        assertThatThrownBy(() -> jobExecutionService.process(message)).isInstanceOf(IllegalStateException.class);

        verify(jobExecutionRepository, never()).updateJobExecution(
            jobExecutionId, new UpdateJobExecution(JobExecutionStatus.COMPLETED, null, null)
        );
        verify(jobPublisher, never()).publish(any());
    }

    @Test
    void should_skip_a_job_that_is_already_completed() {
        givenJobExecution(JobExecutionStatus.COMPLETED, 1);

        jobExecutionService.process(message);

        verify(jobExecutionRepository, never()).updateJobExecution(any(), any());
        verify(handler, never()).execute(any());
    }

    @Test
    void should_throw_not_found_when_processing_a_missing_job() {
        when(jobExecutionRepository.findJobExecutionById(jobExecutionId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> jobExecutionService.process(message)).isInstanceOf(NotFoundException.class);

        verify(jobExecutionRepository, never()).updateJobExecution(any(), any());
    }

    @Test
    void should_throw_not_found_without_starting_the_job_when_no_handler_exists_for_the_step_type() {
        givenJobExecution(JobExecutionStatus.PENDING, 0);
        givenWorkflowExecution(WorkflowExecutionStatus.RUNNING);
        WorkflowStep step = step(null);
        when(step.getStepType()).thenReturn(StepType.NOTIFY);
        when(workflowStepRepository.findWorkflowStepById(stepId)).thenReturn(Optional.of(step));

        assertThatThrownBy(() -> jobExecutionService.process(message)).isInstanceOf(NotFoundException.class);

        verify(jobExecutionRepository, never()).updateJobExecution(any(), any());
    }

    @Test
    void should_increment_the_stored_attempt_count_and_record_the_error() {
        givenJobExecution(JobExecutionStatus.RUNNING, 2);

        int attempt = jobExecutionService.incrementAttemptCount(jobExecutionId, "boom");

        assertThat(attempt).isEqualTo(3);
        verify(jobExecutionRepository).updateJobExecution(jobExecutionId, new UpdateJobExecution(null, 3, "boom"));
    }

    @Test
    void should_mark_the_job_and_its_run_failed() {
        JobExecution jobExecution = givenJobExecution(JobExecutionStatus.RUNNING, 5);
        when(jobExecutionRepository.updateJobExecution(any(), any())).thenReturn(jobExecution);

        jobExecutionService.markFailed(jobExecutionId);

        verify(jobExecutionRepository).updateJobExecution(
            jobExecutionId, new UpdateJobExecution(JobExecutionStatus.FAILED, null, null)
        );
        verify(workflowExecutionRepository).transitionStatus(
            workflowExecutionId, WorkflowExecutionStatus.RUNNING, WorkflowExecutionStatus.FAILED
        );
    }

    @Test
    void should_not_mark_a_finished_job_failed() {
        givenJobExecution(JobExecutionStatus.COMPLETED, 1);

        jobExecutionService.markFailed(jobExecutionId);

        verify(jobExecutionRepository, never()).updateJobExecution(any(), any());
        verify(workflowExecutionRepository, never()).transitionStatus(any(), any(), any());
    }

    private JobExecution givenJobExecution(JobExecutionStatus status, int attemptCount) {
        JobExecution jobExecution = mock(JobExecution.class, withSettings().strictness(Strictness.LENIENT));
        when(jobExecution.getId()).thenReturn(jobExecutionId);
        when(jobExecution.getExecutionId()).thenReturn(workflowExecutionId);
        when(jobExecution.getStepId()).thenReturn(stepId);
        when(jobExecution.getStatus()).thenReturn(status);
        when(jobExecution.getAttemptCount()).thenReturn(attemptCount);
        when(jobExecutionRepository.findJobExecutionById(jobExecutionId)).thenReturn(Optional.of(jobExecution));
        return jobExecution;
    }

    private void givenWorkflowExecution(WorkflowExecutionStatus status) {
        WorkflowExecution workflowExecution = workflowExecution(status);
        when(workflowExecutionRepository.findWorkflowExecutionById(workflowExecutionId))
            .thenReturn(Optional.of(workflowExecution));
    }

    private WorkflowExecution workflowExecution(WorkflowExecutionStatus status) {
        WorkflowExecution workflowExecution = mock(WorkflowExecution.class, withSettings().strictness(Strictness.LENIENT));
        when(workflowExecution.getId()).thenReturn(workflowExecutionId);
        when(workflowExecution.getWorkflowId()).thenReturn(workflowId);
        when(workflowExecution.getStatus()).thenReturn(status);
        return workflowExecution;
    }

    private void givenStep(String config) {
        WorkflowStep step = step(config);
        when(workflowStepRepository.findWorkflowStepById(stepId)).thenReturn(Optional.of(step));
    }

    private WorkflowStep step(String config) {
        WorkflowStep step = mock(WorkflowStep.class, withSettings().strictness(Strictness.LENIENT));
        when(step.getId()).thenReturn(stepId);
        when(step.getStepType()).thenReturn(StepType.VALIDATE);
        when(step.getStepOrder()).thenReturn(STEP_ORDER);
        when(step.getConfig()).thenReturn(config);
        return step;
    }

    private void givenNoNextJob() {
        when(jobExecutionRepository.findNextJobExecution(workflowExecutionId, STEP_ORDER)).thenReturn(Optional.empty());
    }
}
