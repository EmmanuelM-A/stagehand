package com.ema.apigateway.unit.execution;

import com.ema.apigateway.execution.messaging.JobPublisher;
import com.ema.apigateway.execution.messaging.JobReadyEvent;
import com.ema.shared.messaging.JobMessage;
import com.ema.shared.messaging.JobQueues;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.AmqpConnectException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import java.net.ConnectException;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class JobPublisherTest {
    private final JobMessage message = new JobMessage(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());

    @Mock
    private RabbitTemplate rabbitTemplate;

    @InjectMocks
    private JobPublisher jobPublisher;

    @Test
    void should_send_the_event_message_to_the_job_exchange() {
        jobPublisher.publish(new JobReadyEvent(message));

        verify(rabbitTemplate).convertAndSend(JobQueues.JOB_EXCHANGE, JobQueues.JOB_ROUTING_KEY, message);
    }

    @Test
    void should_not_throw_when_the_broker_is_unavailable() {
        doThrow(new AmqpConnectException(new ConnectException("refused")))
            .when(rabbitTemplate).convertAndSend(JobQueues.JOB_EXCHANGE, JobQueues.JOB_ROUTING_KEY, message);

        assertThatCode(() -> jobPublisher.publish(new JobReadyEvent(message))).doesNotThrowAnyException();
    }
}
