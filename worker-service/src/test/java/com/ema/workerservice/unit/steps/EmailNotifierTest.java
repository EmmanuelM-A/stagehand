package com.ema.workerservice.unit.steps;

import com.ema.shared.execution.StepType;
import com.ema.workerservice.config.settings.NotificationSettings;
import com.ema.workerservice.steps.notify.EmailNotifier;
import com.ema.workerservice.steps.notify.Notification;
import com.ema.workerservice.steps.notify.RunFailedNotification;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

class EmailNotifierTest {
    private static final String FROM = "notifications@stagehand.test";
    private static final String FRONTEND_BASE_URL = "http://localhost:5173";
    private static final String OWNER_EMAIL = "owner@example.com";
    private static final String WORKFLOW_NAME = "Monthly import";

    private final UUID executionId = UUID.randomUUID();
    private final JavaMailSender mailSender = mock(JavaMailSender.class);
    private final EmailNotifier notifier = new EmailNotifier(mailSender, new NotificationSettings(FROM, FRONTEND_BASE_URL));

    @Test
    void send_should_email_the_owner_a_link_to_the_run_page() {
        notifier.send(new Notification(OWNER_EMAIL, WORKFLOW_NAME, executionId, "Done.", false));

        SimpleMailMessage message = sentMessage();
        assertThat(message.getFrom()).isEqualTo(FROM);
        assertThat(message.getTo()).containsExactly(OWNER_EMAIL);
        assertThat(message.getSubject()).contains(WORKFLOW_NAME);
        assertThat(message.getText())
            .contains(FRONTEND_BASE_URL + "/runs/" + executionId)
            .contains("Done.")
            .doesNotContain("/api/v1/");
    }

    @Test
    void send_should_say_a_report_is_ready_only_when_the_run_has_one() {
        notifier.send(new Notification(OWNER_EMAIL, WORKFLOW_NAME, executionId, "Done.", true));
        notifier.send(new Notification(OWNER_EMAIL, WORKFLOW_NAME, executionId, "Done.", false));

        ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender, times(2)).send(captor.capture());
        assertThat(captor.getAllValues().get(0).getText()).contains("report is ready");
        assertThat(captor.getAllValues().get(1).getText()).doesNotContain("report is ready");
    }

    @Test
    void send_run_failed_should_email_the_owner_a_link_to_the_run_page_with_the_error() {
        notifier.sendRunFailed(new RunFailedNotification(
            OWNER_EMAIL, WORKFLOW_NAME, executionId, StepType.VALIDATE, 1, "Missing column 'date'"
        ));

        SimpleMailMessage message = sentMessage();
        assertThat(message.getTo()).containsExactly(OWNER_EMAIL);
        assertThat(message.getSubject()).contains(WORKFLOW_NAME);
        assertThat(message.getText())
            .contains(FRONTEND_BASE_URL + "/runs/" + executionId)
            .contains("Missing column 'date'");
    }

    @Test
    void settings_without_a_frontend_base_url_should_fail_to_load() {
        assertThatThrownBy(() -> new NotificationSettings(FROM, null)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new NotificationSettings(FROM, "  ")).isInstanceOf(IllegalStateException.class);
    }

    private SimpleMailMessage sentMessage() {
        ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender).send(captor.capture());
        return captor.getValue();
    }
}
