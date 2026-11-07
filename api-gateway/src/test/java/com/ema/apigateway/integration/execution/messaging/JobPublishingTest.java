package com.ema.apigateway.integration.execution.messaging;

import com.ema.apigateway.auth.domain.UserRole;
import com.ema.apigateway.auth.entities.User;
import com.ema.apigateway.execution.services.ExecutionService;
import com.ema.apigateway.support.AbstractPostgresTest;
import com.ema.apigateway.workflow.entities.Workflow;
import com.ema.apigateway.workflow.entities.WorkflowStep;
import com.ema.shared.execution.StepType;
import com.ema.shared.messaging.JobMessage;
import com.ema.shared.messaging.JobQueues;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * Checks that a job message is only sent to RabbitMQ once the transaction that saved its rows has committed.
 * These tests commit real data, so they run outside the usual rolled-back test transaction and clean up after
 * themselves.
 */
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Tag("integration:messaging")
class JobPublishingTest extends AbstractPostgresTest {

    @Autowired
    private ExecutionService executionService;

    @Autowired
    private RabbitTemplate rabbitTemplate;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private DataSource dataSource;

    @PersistenceContext
    private EntityManager entityManager;

    private UUID userId;
    private UUID workflowId;

    @BeforeEach
    void setUp() {
        Mockito.reset(rabbitTemplate);

        transactionTemplate.executeWithoutResult(status -> {
            User user = new User("user-" + UUID.randomUUID() + "@example.com", "hashed-password", UserRole.USER);
            entityManager.persist(user);
            Workflow workflow = new Workflow(user.getId(), "Workflow");
            entityManager.persist(workflow);
            for (int i = 1; i <= 2; i++) {
                entityManager.persist(new WorkflowStep(workflow.getId(), i, StepType.VALIDATE, "{}"));
            }
            userId = user.getId();
            workflowId = workflow.getId();
        });
    }

    @AfterEach
    void tearDown() {
        jdbcTemplate.update(
            "DELETE FROM job_executions WHERE execution_id IN (SELECT id FROM workflow_executions WHERE workflow_id = ?)",
            workflowId
        );
        jdbcTemplate.update("DELETE FROM workflow_executions WHERE workflow_id = ?", workflowId);
        jdbcTemplate.update("DELETE FROM workflow_steps WHERE workflow_id = ?", workflowId);
        jdbcTemplate.update("DELETE FROM workflows WHERE id = ?", workflowId);
        jdbcTemplate.update("DELETE FROM users WHERE id = ?", userId);
    }

    @Test
    void should_publish_the_first_job_only_once_its_rows_are_committed() {
        AtomicBoolean rowsVisibleAtPublish = new AtomicBoolean(false);
        doAnswer(invocation -> {
            JobMessage message = invocation.getArgument(2);
            rowsVisibleAtPublish.set(isJobVisibleFromAnotherConnection(message.jobExecutionId()));
            return null;
        }).when(rabbitTemplate).convertAndSend(eq(JobQueues.JOB_EXCHANGE), eq(JobQueues.JOB_ROUTING_KEY), any(Object.class));

        UUID runId = executionService.startExecution(workflowId, userId).id();

        ArgumentCaptor<Object> sent = ArgumentCaptor.forClass(Object.class);
        verify(rabbitTemplate).convertAndSend(eq(JobQueues.JOB_EXCHANGE), eq(JobQueues.JOB_ROUTING_KEY), sent.capture());
        JobMessage message = (JobMessage) sent.getValue();
        assertThat(message.executionId()).isEqualTo(runId);
        assertThat(message.stepId()).isEqualTo(firstStepId());
        assertThat(rowsVisibleAtPublish).isTrue();
    }

    @Test
    void should_not_publish_while_the_transaction_is_open_or_after_it_rolls_back() {
        transactionTemplate.executeWithoutResult(status -> {
            executionService.startExecution(workflowId, userId);

            verifyNoInteractions(rabbitTemplate);
            status.setRollbackOnly();
        });

        verifyNoInteractions(rabbitTemplate);
        assertThat(countRuns()).isZero();
    }

    /**
     * Looks the job up on a fresh connection, which only sees committed rows, the same way the worker would.
     */
    private boolean isJobVisibleFromAnotherConnection(UUID jobExecutionId) throws SQLException {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement("SELECT 1 FROM job_executions WHERE id = ?")) {
            statement.setObject(1, jobExecutionId);
            try (ResultSet result = statement.executeQuery()) {
                return result.next();
            }
        }
    }

    private UUID firstStepId() {
        return jdbcTemplate.queryForObject(
            "SELECT id FROM workflow_steps WHERE workflow_id = ? AND step_order = 1", UUID.class, workflowId
        );
    }

    private long countRuns() {
        Long count = jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM workflow_executions WHERE workflow_id = ?", Long.class, workflowId
        );
        return count == null ? 0 : count;
    }
}
