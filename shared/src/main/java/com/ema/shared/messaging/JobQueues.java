package com.ema.shared.messaging;

/**
 * A class that contains the names of the queues used for job processing.
 */
public final class JobQueues {
    public static final String JOB_EXCHANGE = "stagehand.jobs";
    public static final String JOB_QUEUE = "stagehand.jobs.queue";
    public static final String JOB_ROUTING_KEY = "job.run";
    public static final String DEAD_LETTER_EXCHANGE = "stagehand.jobs.dlx";
    public static final String DEAD_LETTER_QUEUE = "stagehand.jobs.dlq";
    public static final String DEAD_LETTER_ROUTING_KEY = "job.dead";

    private JobQueues() {}
}
