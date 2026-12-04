package com.ema.workerservice.steps.notify;

import com.ema.workerservice.config.settings.NotificationSettings;
import lombok.RequiredArgsConstructor;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class EmailNotifier implements Notifier {
    private final JavaMailSender mailSender;
    private final NotificationSettings notificationSettings;

    @Override
    public void send(Notification notification) {
        SimpleMailMessage message = new SimpleMailMessage();

        message.setFrom(notificationSettings.from());
        message.setTo(notification.ownerEmail());
        message.setSubject("Workflow Notification: " + notification.workflowName());
        message.setText(buildNotificationBody(notification));

        mailSender.send(message);
    }

    @Override
    public void sendRunFailed(RunFailedNotification notification) {
        if (notificationSettings.from() == null || notificationSettings.from().isBlank()) {
            throw new IllegalStateException(
                "Notification 'from' email address is not configured. " +
                    "Please set the 'NOTIFICATIONS_FROM' environment variable."
            );
        }

        SimpleMailMessage message = new SimpleMailMessage();

        message.setFrom(notificationSettings.from());
        message.setTo(notification.ownerEmail());
        message.setSubject("Workflow Run Failed: " + notification.workflowName());
        message.setText(buildRunFailedBody(notification));

        mailSender.send(message);
    }

    private String buildRunFailedBody(RunFailedNotification notification) {
        return String.format(
            """
            Hello,
            
            The workflow '%s' has failed during execution (ID: %s).
            The failure occurred at %s.
            The error details: %s
            
            Please check the workflow configuration and logs for more information.
            
            Best regards,
            Your Workflow Service
            """,
            notification.workflowName(),
            notification.executionId(),
            notification.stepName(),
            notification.lastError() == null ? "No error details available" : notification.lastError()
        );
    }

    private String buildNotificationBody(Notification notification) {
        return String.format(
            """
            Hello,
            
            The workflow '%s' has completed a step during execution (ID: %s).
            The step message: %s
            
            You can view the report here: %s
            
            Best regards,
            Your Workflow Service
            """,
            notification.workflowName(),
            notification.executionId(),
            notification.stepMessage(),
            notification.reportLink() == null ? "No report available" : notification.reportLink()
        );
    }
}
