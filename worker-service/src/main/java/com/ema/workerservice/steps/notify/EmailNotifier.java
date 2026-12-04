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
            RunFailedNotification.stepName(notification.stepOrder(), notification.stepType()),
            notification.lastError()
        );
    }

    // NOTE: I could make it so the 'Your Workflow Service' part is configurable, but I think it's fine to leave it as
    // NOTE: is for now. If we want to make it configurable, we can add a new property in the NotificationSettings
    // NOTE: class and use it here.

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
            notification.reportLink().orElse("No report link available")
        );
    }
}
