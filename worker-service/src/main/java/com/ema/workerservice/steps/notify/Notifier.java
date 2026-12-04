package com.ema.workerservice.steps.notify;

/**
 * Tells a workflow's owner that a run reached a notify step. Implementations decide how, e.g. by logging
 * or by email.
 */
public interface Notifier {
    void send(Notification notification);

    void sendRunFailed(RunFailedNotification notification);
}
