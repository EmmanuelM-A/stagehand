package com.ema.shared.messaging;

import java.util.UUID;

public class ExecutionChannels {
    public static final String PREFIX = "stagehand.execution-events:";
    public static final String PATTERN = PREFIX + "*";

    public static String channel(UUID executionId) {
        return PREFIX + executionId.toString();
    }
}
