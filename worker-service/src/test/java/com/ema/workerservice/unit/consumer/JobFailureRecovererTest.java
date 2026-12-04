package com.ema.workerservice.unit.consumer;

import com.ema.shared.messaging.JobMessage;
import com.ema.workerservice.consumer.JobFailureRecoverer;
import com.ema.workerservice.exceptions.LockNotAcquiredException;
import com.ema.workerservice.execution.services.JobExecutionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.support.ListenerExecutionFailedException;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import tools.jackson.databind.json.JsonMapper;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class JobFailureRecovererTest {
    private final JobMessage jobMessage = new JobMessage(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
    private final Message message = new JacksonJsonMessageConverter().toMessage(jobMessage, new MessageProperties());

    @Mock
    private JobExecutionService jobExecutionService;

    private JobFailureRecoverer recoverer;

    @BeforeEach
    void setUp() {
        recoverer = new JobFailureRecoverer(jobExecutionService, JsonMapper.builder().build());
    }

    @Test
    void should_mark_the_job_failed_then_reject_it_to_the_dead_letter_queue() {
        Throwable cause = failure(new IllegalStateException("boom"));

        assertThatThrownBy(() -> recoverer.recover(message, cause)).isInstanceOf(ListenerExecutionFailedException.class);

        verify(jobExecutionService).markFailed(jobMessage.jobExecutionId());
    }

    @Test
    void should_dead_letter_without_marking_the_job_failed_when_its_lock_was_never_free() {
        Throwable cause = failure(new LockNotAcquiredException("locked", "JOB_EXECUTION_LOCKED"));

        assertThatThrownBy(() -> recoverer.recover(message, cause)).isInstanceOf(ListenerExecutionFailedException.class);

        verify(jobExecutionService, never()).markFailed(any());
    }

    @Test
    void should_still_dead_letter_when_marking_the_job_failed_throws() {
        doThrow(new IllegalStateException("db down")).when(jobExecutionService).markFailed(any());
        Throwable cause = failure(new IllegalStateException("boom"));

        assertThatThrownBy(() -> recoverer.recover(message, cause)).isInstanceOf(ListenerExecutionFailedException.class);
    }

    private Throwable failure(Throwable cause) {
        return new ListenerExecutionFailedException("Listener threw exception", cause, message);
    }
}
