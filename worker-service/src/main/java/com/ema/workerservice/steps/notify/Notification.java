package com.ema.workerservice.steps.notify;

import java.util.UUID;

public record Notification(
    String ownerEmail,
    String workflowName,
    UUID executionId,
    String stepMessage,
    boolean hasReport
) {
}
