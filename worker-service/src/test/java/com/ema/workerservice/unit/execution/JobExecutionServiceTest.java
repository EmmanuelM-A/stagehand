package com.ema.workerservice.unit.execution;

import com.ema.shared.execution.JobExecutionStatus;
import com.ema.shared.messaging.JobMessage;
import com.ema.workerservice.config.settings.WorkerSettings;
import com.ema.workerservice.exceptions.NotFoundException;
import com.ema.workerservice.execution.dto.UpdateJobExecution;
import com.ema.workerservice.execution.entities.JobExecution;
import com.ema.workerservice.execution.repositories.JobExecutionRepository;
import com.ema.workerservice.execution.services.JobExecutionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class JobExecutionServiceTest {
    private final JobMessage message = new JobMessage(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
    private final UUID jobExecutionId = message.jobExecutionId();

    @Mock
    private JobExecutionRepository jobExecutionRepository;

    @Mock
    private PlatformTransactionManager transactionManager;

    private JobExecutionService jobExecutionService;

    @BeforeEach
    void setUp() {
        // A real TransactionTemplate over a mocked manager so the transaction callbacks actually run.
        WorkerSettings settings = new WorkerSettings(Duration.ofSeconds(30), Duration.ZERO);
        jobExecutionService = new JobExecutionService(
            jobExecutionRepository, new TransactionTemplate(transactionManager), settings
        );
    }

    @Test
    void should_mark_the_job_running_then_completed() {
        givenJobExecution(JobExecutionStatus.PENDING, 0);

        jobExecutionService.process(message);

        InOrder order = inOrder(jobExecutionRepository);
        order.verify(jobExecutionRepository).updateJobExecution(
            jobExecutionId, new UpdateJobExecution(JobExecutionStatus.RUNNING, null, null)
        );
        order.verify(jobExecutionRepository).updateJobExecution(
            jobExecutionId, new UpdateJobExecution(JobExecutionStatus.COMPLETED, null, null)
        );
    }

    @Test
    void should_skip_a_job_that_is_already_completed() {
        givenJobExecution(JobExecutionStatus.COMPLETED, 1);

        jobExecutionService.process(message);

        verify(jobExecutionRepository, never()).updateJobExecution(any(), any());
    }

    @Test
    void should_throw_not_found_when_processing_a_missing_job() {
        when(jobExecutionRepository.findJobExecutionById(jobExecutionId)).thenReturn(Optional.empty());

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

    private void givenJobExecution(JobExecutionStatus status, int attemptCount) {
        JobExecution jobExecution = new JobExecution(message.executionId(), message.stepId());
        jobExecution.setStatus(status);
        jobExecution.setAttemptCount(attemptCount);
        when(jobExecutionRepository.findJobExecutionById(jobExecutionId)).thenReturn(Optional.of(jobExecution));
    }
}
