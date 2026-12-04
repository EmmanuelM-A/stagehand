package com.ema.shared.messaging;

import java.util.UUID;

/**
 * A record that represents a message containing job execution information.
 */
public record JobMessage(UUID jobExecutionId, UUID executionId, UUID stepId) {
}
