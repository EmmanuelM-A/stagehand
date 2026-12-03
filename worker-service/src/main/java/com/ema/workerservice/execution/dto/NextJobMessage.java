package com.ema.workerservice.execution.dto;

import com.ema.shared.messaging.JobMessage;

import java.util.Optional;

public record NextJobMessage(
    Optional<JobMessage> next,
    boolean runCompleted
) {}
