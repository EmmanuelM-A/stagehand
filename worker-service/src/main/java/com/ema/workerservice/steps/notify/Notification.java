package com.ema.workerservice.steps.notify;

import java.util.UUID;

public record Notification(UUID workflowId, UUID executionId, String message) {
}
