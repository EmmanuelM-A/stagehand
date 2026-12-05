package com.ema.workerservice.steps.notify;

import com.ema.workerservice.config.settings.NotificationSettings;
import lombok.RequiredArgsConstructor;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

import java.util.UUID;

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
            
            View the run and retry it here: %s
            
            Please check the workflow configuration and logs for more information.
            
            Best regards,
            Your Workflow Service
            """,
            notification.workflowName(),
            notification.executionId(),
            notification.stepName(),
            notification.lastError() == null ? "No error details available" : notification.lastError(),
            runLink(notification.executionId())
        );
    }

    private String buildNotificationBody(Notification notification) {
        return String.format(
            """
            Hello,
            
            The workflow '%s' has completed a step during execution (ID: %s).
            The step message: %s
            
            View the run here: %s
            %s
            
            Best regards,
            Your Workflow Service
            """,
            notification.workflowName(),
            notification.executionId(),
            notification.stepMessage(),
            runLink(notification.executionId()),
            notification.hasReport() ? "Its report is ready to download from that page." : "This run has no report yet."
        );
    }

    private String runLink(UUID executionId) {
        return notificationSettings.frontendBaseUrl() + "/runs/" + executionId;
    }
}
