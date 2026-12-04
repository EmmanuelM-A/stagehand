package com.ema.workerservice.steps.notify;

import java.util.Optional;
import java.util.UUID;

public record Notification(
    String ownerEmail,
    String workflowName,
    UUID executionId,
    String stepMessage,
    Optional<String> reportLink
) {
}
