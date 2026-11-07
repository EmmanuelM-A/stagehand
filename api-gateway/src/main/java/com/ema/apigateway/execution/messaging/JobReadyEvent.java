package com.ema.apigateway.execution.messaging;

import com.ema.shared.messaging.JobMessage;

public record JobReadyEvent(JobMessage message) {
}
