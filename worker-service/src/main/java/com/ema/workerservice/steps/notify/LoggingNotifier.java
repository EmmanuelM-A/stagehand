package com.ema.workerservice.steps.notify;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

// NOTE: Stands in until section 8 adds email. Remove it then, since two Notifier beans can't both be injected.
@Slf4j
@Component
public class LoggingNotifier implements Notifier {
    @Override
    public void send(Notification notification) {
        log.info(
            "Notification for run '{}' of workflow '{}': {}",
            notification.executionId(),
            notification.workflowId(),
            notification.message()
        );
    }
}
