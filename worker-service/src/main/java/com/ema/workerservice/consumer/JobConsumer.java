package com.ema.workerservice.consumer;

import com.ema.shared.messaging.JobMessage;
import com.ema.shared.messaging.JobQueues;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class JobConsumer {

    @RabbitListener(queues = JobQueues.JOB_QUEUE)
    public void handle(JobMessage message) {
        log.info("Received job '{}'", message.jobExecutionId());
    }
}
