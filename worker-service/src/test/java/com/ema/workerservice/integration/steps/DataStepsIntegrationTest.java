package com.ema.workerservice.integration.steps;

import com.ema.shared.execution.JobExecutionStatus;
import com.ema.shared.execution.StepType;
import com.ema.shared.execution.WorkflowExecutionStatus;
import com.ema.shared.messaging.JobQueues;
import com.ema.workerservice.config.settings.StorageSettings;
import com.ema.workerservice.execution.entities.JobExecution;
import com.ema.workerservice.steps.StepInputResolver;
import com.ema.workerservice.support.AbstractIntegrationTest;
import com.ema.workerservice.support.ExecutionFixtures;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import software.amazon.awssdk.services.s3.S3Client;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

class DataStepsIntegrationTest extends AbstractIntegrationTest {
    private static final String SALES_CSV = """
        date,category,amount,status
        2026-01-01, food ,10.50,PAID
        2026-01-02,travel,100.00,PAID
        2026-01-03,food,5.25,PENDING
        2026-01-04,food,4.00,PAID
        """;

    @Autowired
    private RabbitTemplate rabbitTemplate;

    @Autowired
    private AmqpAdmin amqpAdmin;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private S3Client s3Client;

    @Autowired
    private StorageSettings storageSettings;

    private ExecutionFixtures fixtures;

    @BeforeEach
    void setUp() {
        amqpAdmin.purgeQueue(JobQueues.JOB_QUEUE, false);
        amqpAdmin.purgeQueue(JobQueues.DEAD_LETTER_QUEUE, false);
        redisTemplate.delete(redisTemplate.keys("job-lock:*"));
        fixtures = new ExecutionFixtures(jdbcTemplate, jobExecutionRepository, s3Client, storageSettings);
        fixtures.deleteAll();
    }

    @Test
    void should_validate_transform_and_report_on_the_input_file() {
        List<JobExecution> jobs = fixtures.givenRunWithInput(SALES_CSV, List.of(
            Map.entry(StepType.VALIDATE, """
                {"requiredColumns": ["category", "amount", "status"], "numericColumns": ["amount"]}"""),
            Map.entry(StepType.TRANSFORM, """
                {"operations": [
                    {"op": "trim"},
                    {"op": "filterRows", "column": "status", "equals": "PAID"},
                    {"op": "selectColumns", "columns": ["category", "amount"]}
                ]}"""),
            Map.entry(StepType.GENERATE_REPORT, """
                {"groupBy": "category", "sumColumns": ["amount"]}""")
        ));
        UUID runId = jobs.get(0).getExecutionId();

        publish(jobs.get(0));

        awaitRunStatus(runId, WorkflowExecutionStatus.COMPLETED);
        assertThat(fixtures.readObject(StepInputResolver.transformOutputKey(runId, 2))).isEqualTo(csv(
            "category,amount",
            "food,10.50",
            "travel,100.00",
            "food,4.00"
        ));
        assertThat(fixtures.readObject(StepInputResolver.reportKey(runId))).isEqualTo(csv(
            "category,row_count,amount_sum",
            "food,2,14.50",
            "travel,1,100.00"
        ));
        UUID reportFileId = fixtures.reportFileIdOf(runId);
        assertThat(reportFileId).isNotNull();
        assertThat(fixtures.fileStorageKeyOf(reportFileId)).isEqualTo(StepInputResolver.reportKey(runId));
        assertThat(fixtures.fileOwnerOf(reportFileId)).isEqualTo(fixtures.ownerOf(fixtures.workflowIdOf(runId)));
    }

    @Test
    void should_fail_the_run_at_validate_without_retrying_when_the_csv_is_malformed() {
        List<JobExecution> jobs = fixtures.givenRunWithInput("category,amount\nfood,1\ntravel\n", List.of(
            Map.entry(StepType.VALIDATE, "{}"),
            Map.entry(StepType.TRANSFORM, """
                {"operations": [{"op": "trim"}]}""")
        ));
        UUID runId = jobs.get(0).getExecutionId();

        publish(jobs.get(0));

        awaitRunStatus(runId, WorkflowExecutionStatus.FAILED);
        JobExecution validate = fixtures.reload(jobs.get(0));
        assertThat(validate.getStatus()).isEqualTo(JobExecutionStatus.FAILED);
        assertThat(validate.getAttemptCount()).isZero();
        assertThat(validate.getLastError()).isNotBlank();
        assertThat(fixtures.reload(jobs.get(1)).getStatus()).isEqualTo(JobExecutionStatus.PENDING);
        assertThat(fixtures.listObjectKeys("executions/" + runId + "/")).isEmpty();
        assertThat(fixtures.reportFileIdOf(runId)).isNull();
    }

    @Test
    void should_not_add_a_second_report_when_the_report_step_runs_again() {
        List<JobExecution> jobs = fixtures.givenRunWithInput("category,amount\nfood,1\n", List.of(
            Map.entry(StepType.GENERATE_REPORT, "{}")
        ));
        UUID runId = jobs.get(0).getExecutionId();
        publish(jobs.get(0));
        awaitRunStatus(runId, WorkflowExecutionStatus.COMPLETED);
        UUID firstReportFileId = fixtures.reportFileIdOf(runId);

        fixtures.resetForRetry(jobs.get(0));
        publish(jobs.get(0));

        awaitRunStatus(runId, WorkflowExecutionStatus.COMPLETED);
        assertThat(fixtures.reportFileIdOf(runId)).isEqualTo(firstReportFileId);
        assertThat(fixtures.countFilesWithKey(StepInputResolver.reportKey(runId))).isEqualTo(1);
        assertThat(fixtures.listObjectKeys("executions/" + runId + "/"))
            .containsExactly(StepInputResolver.reportKey(runId));
    }

    private void publish(JobExecution job) {
        rabbitTemplate.convertAndSend(
            JobQueues.JOB_EXCHANGE, JobQueues.JOB_ROUTING_KEY, ExecutionFixtures.messageFor(job)
        );
    }

    private void awaitRunStatus(UUID runId, WorkflowExecutionStatus status) {
        await().atMost(Duration.ofSeconds(20)).until(() -> fixtures.runStatus(runId) == status);
    }

    private static String csv(String... lines) {
        return String.join("\r\n", lines) + "\r\n";
    }
}
