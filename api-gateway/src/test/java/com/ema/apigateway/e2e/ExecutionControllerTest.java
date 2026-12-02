package com.ema.apigateway.e2e;

import com.ema.apigateway.support.AbstractPostgresTest;
import com.ema.shared.messaging.JobMessage;
import com.ema.shared.messaging.JobQueues;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end tests for the execution endpoints: starting and listing runs under /workflows/{id}/executions, and
 * reading, cancelling and retrying them under /executions/{id}. Requests run through the real security filter
 * chain, controllers, services and repositories against Postgres. There is no test-managed transaction, so every
 * request commits for real, and RabbitMQ is the test profile's mock template.
 */
@AutoConfigureMockMvc
class ExecutionControllerTest extends AbstractPostgresTest {

    private static final String PASSWORD = "P@ssword123";
    private static final String WORKFLOWS = "/api/v1/workflows";
    private static final String EXECUTIONS = "/api/v1/executions";
    private static final String UNKNOWN_ID = "11111111-1111-1111-1111-111111111111";
    private static final String ID = "{id}";

    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private RabbitTemplate rabbitTemplate;

    private record Session(UUID userId, String token) {}

    @BeforeEach
    void resetBroker() {
        Mockito.reset(rabbitTemplate);
    }

    @AfterEach
    @SuppressWarnings("SqlWithoutWhere")
    void cleanUp() {
        jdbcTemplate.update("DELETE FROM job_executions");
        jdbcTemplate.update("DELETE FROM workflow_executions");
        jdbcTemplate.update("DELETE FROM file_metadata");
        jdbcTemplate.update("DELETE FROM workflow_steps");
        jdbcTemplate.update("DELETE FROM workflows");
        jdbcTemplate.update("DELETE FROM refresh_tokens");
        jdbcTemplate.update("DELETE FROM users");
    }

    // ARGUMENT SOURCES

    private static Stream<Arguments> allEndpoints() {
        return Stream.concat(workflowScopedEndpoints(UNKNOWN_ID), executionScopedEndpoints(UNKNOWN_ID));
    }

    private static Stream<Arguments> workflowScopedEndpoints(String workflowId) {
        return Stream.of(
            arguments("POST", WORKFLOWS + "/" + workflowId + "/executions"),
            arguments("GET", WORKFLOWS + "/" + workflowId + "/executions")
        );
    }

    private static Stream<Arguments> executionScopedEndpoints(String executionId) {
        return Stream.of(
            arguments("GET", EXECUTIONS + "/" + executionId),
            arguments("GET", EXECUTIONS + "/" + executionId + "/jobs"),
            arguments("POST", EXECUTIONS + "/" + executionId + "/cancel"),
            arguments("POST", EXECUTIONS + "/" + executionId + "/retry")
        );
    }

    private static Stream<Arguments> nonUuidEndpoints() {
        return Stream.concat(workflowScopedEndpoints("not-a-uuid"), executionScopedEndpoints("not-a-uuid"));
    }

    // AUTHENTICATION

    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("allEndpoints")
    void endpoints_without_a_token_should_return_401(String method, String path) throws Exception {
        mockMvc.perform(request(method, path)).andExpect(status().isUnauthorized());
    }

    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("allEndpoints")
    void endpoints_with_a_malformed_bearer_token_should_return_401(String method, String path) throws Exception {
        mockMvc.perform(request(method, path).header("Authorization", "Bearer not-a-jwt"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void start_without_a_token_should_not_create_a_run_or_publish() throws Exception {
        Session owner = registerAndLogin("execution-anonymous@example.com");
        UUID workflowId = createWorkflow(owner, 2);

        mockMvc.perform(post(WORKFLOWS + "/" + workflowId + "/executions")).andExpect(status().isUnauthorized());

        assertThat(runCount(workflowId)).isZero();
        assertNothingPublished();
    }

    // PATH VARIABLES AND OWNERSHIP

    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("allEndpoints")
    void unknown_ids_should_return_404(String method, String path) throws Exception {
        Session session = registerAndLogin("execution-unknown@example.com");

        mockMvc.perform(authed(request(method, path), session)).andExpect(status().isNotFound());
    }

    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("nonUuidEndpoints")
    void non_uuid_ids_should_return_400(String method, String path) throws Exception {
        Session session = registerAndLogin("execution-non-uuid@example.com");

        mockMvc.perform(authed(request(method, path), session)).andExpect(status().isBadRequest());
    }

    @Test
    void starting_or_listing_runs_of_another_users_workflow_should_return_403() throws Exception {
        Session owner = registerAndLogin("execution-owner@example.com");
        Session intruder = registerAndLogin("execution-intruder@example.com");
        UUID workflowId = createWorkflow(owner, 2);

        mockMvc.perform(authed(post(WORKFLOWS + "/" + workflowId + "/executions"), intruder))
            .andExpect(status().isForbidden());
        mockMvc.perform(authed(get(WORKFLOWS + "/" + workflowId + "/executions"), intruder))
            .andExpect(status().isForbidden());

        assertThat(runCount(workflowId)).isZero();
        assertNothingPublished();
    }

    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("otherUsersRunEndpoints")
    void another_users_run_should_return_403_and_leave_it_unchanged(String method, String path) throws Exception {
        Session owner = registerAndLogin("execution-owner@example.com");
        Session intruder = registerAndLogin("execution-intruder@example.com");
        UUID runId = startRun(owner, createWorkflow(owner, 2));
        failRunAtStep(runId, 0);
        Mockito.reset(rabbitTemplate);

        mockMvc.perform(authed(request(method, path.replace(ID, runId.toString())), intruder))
            .andExpect(status().isForbidden());

        assertThat(runStatus(runId)).isEqualTo("FAILED");
        assertThat(jobStatuses(runId)).containsExactly("FAILED", "PENDING");
        assertNothingPublished();
    }

    private static Stream<Arguments> otherUsersRunEndpoints() {
        return executionScopedEndpoints(ID);
    }

    // START

    @Test
    void start_should_return_201_create_a_pending_job_per_step_and_publish_the_first() throws Exception {
        Session session = registerAndLogin("execution-start@example.com");
        UUID workflowId = createWorkflow(session, 3);

        MvcResult result = mockMvc.perform(authed(post(WORKFLOWS + "/" + workflowId + "/executions"), session))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.id").isNotEmpty())
            .andExpect(jsonPath("$.data.workflowId").value(workflowId.toString()))
            .andExpect(jsonPath("$.data.status").value("RUNNING"))
            .andExpect(jsonPath("$.data.startedAt").isNotEmpty())
            .andReturn();

        UUID runId = UUID.fromString(JsonPath.read(result.getResponse().getContentAsString(), "$.data.id"));
        assertThat(runStatus(runId)).isEqualTo("RUNNING");
        assertThat(jobStatuses(runId)).containsExactly("PENDING", "PENDING", "PENDING");
        assertThat(publishedMessage().jobExecutionId()).isEqualTo(jobIds(runId).get(0));
    }

    @Test
    void start_for_a_workflow_without_steps_should_return_409_and_create_nothing() throws Exception {
        Session session = registerAndLogin("execution-no-steps@example.com");
        UUID workflowId = createWorkflow(session, 1);
        jdbcTemplate.update("DELETE FROM workflow_steps WHERE workflow_id = ?", workflowId);

        mockMvc.perform(authed(post(WORKFLOWS + "/" + workflowId + "/executions"), session))
            .andExpect(status().isConflict());

        assertThat(runCount(workflowId)).isZero();
        assertNothingPublished();
    }

    @Test
    void start_with_an_owned_file_should_return_201_with_the_input_file() throws Exception {
        Session session = registerAndLogin("execution-with-file@example.com");
        UUID workflowId = createWorkflow(session, 1);
        makeDataWorkflow(workflowId);
        UUID fileId = insertFile(session.userId());

        mockMvc.perform(authed(post(WORKFLOWS + "/" + workflowId + "/executions"), session)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"fileId\":\"" + fileId + "\"}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.inputFileId").value(fileId.toString()));
    }

    @Test
    void start_for_a_data_workflow_without_a_file_should_return_400_and_create_nothing() throws Exception {
        Session session = registerAndLogin("execution-no-file@example.com");
        UUID workflowId = createWorkflow(session, 1);
        makeDataWorkflow(workflowId);

        mockMvc.perform(authed(post(WORKFLOWS + "/" + workflowId + "/executions"), session))
            .andExpect(status().isBadRequest());

        assertThat(runCount(workflowId)).isZero();
        assertNothingPublished();
    }

    @Test
    void start_with_another_users_file_should_return_403_and_create_nothing() throws Exception {
        Session session = registerAndLogin("execution-owner@example.com");
        Session other = registerAndLogin("execution-file-owner@example.com");
        UUID workflowId = createWorkflow(session, 1);
        makeDataWorkflow(workflowId);
        UUID othersFile = insertFile(other.userId());

        mockMvc.perform(authed(post(WORKFLOWS + "/" + workflowId + "/executions"), session)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"fileId\":\"" + othersFile + "\"}"))
            .andExpect(status().isForbidden());

        assertThat(runCount(workflowId)).isZero();
        assertNothingPublished();
    }

    // LIST AND GET

    @Test
    void list_should_return_200_with_every_run_newest_first() throws Exception {
        Session session = registerAndLogin("execution-list@example.com");
        UUID workflowId = createWorkflow(session, 1);
        UUID first = startRun(session, workflowId);
        Thread.sleep(10);
        UUID second = startRun(session, workflowId);
        Thread.sleep(10);
        UUID third = startRun(session, workflowId);

        mockMvc.perform(authed(get(WORKFLOWS + "/" + workflowId + "/executions"), session))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content.length()").value(3))
            .andExpect(jsonPath("$.data.content[0].id").value(third.toString()))
            .andExpect(jsonPath("$.data.content[1].id").value(second.toString()))
            .andExpect(jsonPath("$.data.content[2].id").value(first.toString()))
            .andExpect(jsonPath("$.data.totalElements").value(3));
    }

    @Test
    void list_should_page_results() throws Exception {
        Session session = registerAndLogin("execution-list-page@example.com");
        UUID workflowId = createWorkflow(session, 1);
        for (int i = 0; i < 3; i++) {
            startRun(session, workflowId);
        }

        mockMvc.perform(authed(get(WORKFLOWS + "/" + workflowId + "/executions?page=1&size=2"), session))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content.length()").value(1))
            .andExpect(jsonPath("$.data.totalElements").value(3));
    }

    @Test
    void list_should_return_an_empty_page_for_a_workflow_that_never_ran() throws Exception {
        Session session = registerAndLogin("execution-list-empty@example.com");
        UUID workflowId = createWorkflow(session, 1);

        mockMvc.perform(authed(get(WORKFLOWS + "/" + workflowId + "/executions"), session))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content.length()").value(0))
            .andExpect(jsonPath("$.data.totalElements").value(0));
    }

    @Test
    void get_should_return_200_with_the_run() throws Exception {
        Session session = registerAndLogin("execution-get@example.com");
        UUID workflowId = createWorkflow(session, 1);
        UUID runId = startRun(session, workflowId);

        mockMvc.perform(authed(get(EXECUTIONS + "/" + runId), session))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.id").value(runId.toString()))
            .andExpect(jsonPath("$.data.workflowId").value(workflowId.toString()))
            .andExpect(jsonPath("$.data.status").value("RUNNING"));
    }

    @Test
    void jobs_should_return_200_with_the_runs_jobs_in_step_order() throws Exception {
        Session session = registerAndLogin("execution-jobs@example.com");
        UUID runId = startRun(session, createWorkflow(session, 3));
        failRunAtStep(runId, 1);
        List<UUID> jobIds = jobIds(runId);

        mockMvc.perform(authed(get(EXECUTIONS + "/" + runId + "/jobs"), session))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content.length()").value(3))
            .andExpect(jsonPath("$.data.content[0].id").value(jobIds.get(0).toString()))
            .andExpect(jsonPath("$.data.content[0].status").value("COMPLETED"))
            .andExpect(jsonPath("$.data.content[1].id").value(jobIds.get(1).toString()))
            .andExpect(jsonPath("$.data.content[1].status").value("FAILED"))
            .andExpect(jsonPath("$.data.content[2].id").value(jobIds.get(2).toString()))
            .andExpect(jsonPath("$.data.content[2].status").value("PENDING"))
            .andExpect(jsonPath("$.data.totalElements").value(3));
    }

    @Test
    void jobs_should_page_results() throws Exception {
        Session session = registerAndLogin("execution-jobs-page@example.com");
        UUID runId = startRun(session, createWorkflow(session, 3));

        mockMvc.perform(authed(get(EXECUTIONS + "/" + runId + "/jobs?page=0&size=2"), session))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content.length()").value(2))
            .andExpect(jsonPath("$.data.totalElements").value(3));
    }

    // CANCEL

    @Test
    void cancel_should_return_200_and_cancel_the_run_and_its_pending_jobs() throws Exception {
        Session session = registerAndLogin("execution-cancel@example.com");
        UUID runId = startRun(session, createWorkflow(session, 3));
        jdbcTemplate.update("UPDATE job_executions SET status = 'RUNNING' WHERE id = ?", jobIds(runId).get(0));

        mockMvc.perform(authed(post(EXECUTIONS + "/" + runId + "/cancel"), session))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.status").value("CANCELLED"))
            .andExpect(jsonPath("$.data.finishedAt").isNotEmpty());

        assertThat(runStatus(runId)).isEqualTo("CANCELLED");
        assertThat(jobStatuses(runId)).containsExactly("RUNNING", "CANCELLED", "CANCELLED");
    }

    @Test
    void cancel_of_a_finished_run_should_return_409_and_leave_it_unchanged() throws Exception {
        Session session = registerAndLogin("execution-cancel-finished@example.com");
        UUID runId = startRun(session, createWorkflow(session, 2));
        failRunAtStep(runId, 1);

        mockMvc.perform(authed(post(EXECUTIONS + "/" + runId + "/cancel"), session))
            .andExpect(status().isConflict());

        assertThat(runStatus(runId)).isEqualTo("FAILED");
        assertThat(jobStatuses(runId)).containsExactly("COMPLETED", "FAILED");
    }

    @Test
    void cancelling_twice_should_return_409_the_second_time() throws Exception {
        Session session = registerAndLogin("execution-cancel-twice@example.com");
        UUID runId = startRun(session, createWorkflow(session, 2));

        mockMvc.perform(authed(post(EXECUTIONS + "/" + runId + "/cancel"), session)).andExpect(status().isOk());
        mockMvc.perform(authed(post(EXECUTIONS + "/" + runId + "/cancel"), session)).andExpect(status().isConflict());

        assertThat(runStatus(runId)).isEqualTo("CANCELLED");
    }

    // RETRY

    @Test
    void retry_should_return_200_reset_the_failed_step_and_publish_it() throws Exception {
        Session session = registerAndLogin("execution-retry@example.com");
        UUID runId = startRun(session, createWorkflow(session, 3));
        failRunAtStep(runId, 1);
        Mockito.reset(rabbitTemplate);

        mockMvc.perform(authed(post(EXECUTIONS + "/" + runId + "/retry"), session))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.status").value("RUNNING"));

        assertThat(runStatus(runId)).isEqualTo("RUNNING");
        assertThat(jobStatuses(runId)).containsExactly("COMPLETED", "PENDING", "PENDING");
        assertThat(publishedMessage().jobExecutionId()).isEqualTo(jobIds(runId).get(1));
    }

    @Test
    void retry_of_a_run_that_has_not_failed_should_return_409_and_publish_nothing() throws Exception {
        Session session = registerAndLogin("execution-retry-running@example.com");
        UUID runId = startRun(session, createWorkflow(session, 2));
        Mockito.reset(rabbitTemplate);

        mockMvc.perform(authed(post(EXECUTIONS + "/" + runId + "/retry"), session))
            .andExpect(status().isConflict());

        assertThat(runStatus(runId)).isEqualTo("RUNNING");
        assertThat(jobStatuses(runId)).containsExactly("PENDING", "PENDING");
        assertNothingPublished();
    }

    // HELPERS

    private Session registerAndLogin(String email) throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(credentials(email)))
            .andExpect(status().isCreated());

        MvcResult login = mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(credentials(email)))
            .andExpect(status().isOk())
            .andReturn();

        String response = login.getResponse().getContentAsString();
        return new Session(
            UUID.fromString(JsonPath.read(response, "$.data.user.id")),
            JsonPath.read(response, "$.data.accessToken")
        );
    }

    private String credentials(String email) {
        return """
            { "email": "%s", "password": "%s" }
            """.formatted(email, PASSWORD);
    }

    private UUID createWorkflow(Session session, int stepCount) throws Exception {
        String steps = Stream.generate(() -> "{\"stepType\":\"NOTIFY\",\"config\":\"{}\"}")
            .limit(stepCount)
            .collect(Collectors.joining(","));

        MvcResult result = mockMvc.perform(authed(post(WORKFLOWS), session)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"workflow\",\"steps\":[" + steps + "]}"))
            .andExpect(status().isCreated())
            .andReturn();

        return UUID.fromString(JsonPath.read(result.getResponse().getContentAsString(), "$.data.id"));
    }

    private UUID startRun(Session session, UUID workflowId) throws Exception {
        MvcResult result = mockMvc.perform(authed(post(WORKFLOWS + "/" + workflowId + "/executions"), session))
            .andExpect(status().isCreated())
            .andReturn();

        return UUID.fromString(JsonPath.read(result.getResponse().getContentAsString(), "$.data.id"));
    }

    /**
     * Puts a run into the state the worker leaves it in when a step runs out of retries: the steps before it
     * completed, that step FAILED, the rest still PENDING, and the run FAILED.
     */
    private void failRunAtStep(UUID runId, int failedIndex) {
        List<UUID> jobIds = jobIds(runId);
        for (int i = 0; i < failedIndex; i++) {
            jdbcTemplate.update("UPDATE job_executions SET status = 'COMPLETED' WHERE id = ?", jobIds.get(i));
        }
        jdbcTemplate.update(
            "UPDATE job_executions SET status = 'FAILED', attempt_count = 6, last_error = 'boom' WHERE id = ?",
            jobIds.get(failedIndex)
        );
        jdbcTemplate.update(
            "UPDATE workflow_executions SET status = 'FAILED', finished_at = now() WHERE id = ?", runId
        );
    }

    private MockHttpServletRequestBuilder authed(MockHttpServletRequestBuilder request, Session session) {
        return request.header("Authorization", "Bearer " + session.token());
    }

    private MockHttpServletRequestBuilder request(String method, String path) {
        return "POST".equals(method) ? post(path) : get(path);
    }

    private List<UUID> jobIds(UUID runId) {
        return jdbcTemplate.queryForList(
            "SELECT job.id FROM job_executions job JOIN workflow_steps step ON step.id = job.step_id " +
                "WHERE job.execution_id = ? ORDER BY step.step_order ASC",
            UUID.class, runId
        );
    }

    private List<String> jobStatuses(UUID runId) {
        return jdbcTemplate.queryForList(
            "SELECT job.status FROM job_executions job JOIN workflow_steps step ON step.id = job.step_id " +
                "WHERE job.execution_id = ? ORDER BY step.step_order ASC",
            String.class, runId
        );
    }

    private String runStatus(UUID runId) {
        return jdbcTemplate.queryForObject("SELECT status FROM workflow_executions WHERE id = ?", String.class, runId);
    }

    private void makeDataWorkflow(UUID workflowId) {
        jdbcTemplate.update("UPDATE workflow_steps SET step_type = 'VALIDATE' WHERE workflow_id = ?", workflowId);
    }

    private UUID insertFile(UUID userId) {
        return jdbcTemplate.queryForObject(
            "INSERT INTO file_metadata (user_id, storage_key, original_filename, content_type) " +
                "VALUES (?, ?, 'data.csv', 'text/csv') RETURNING id",
            UUID.class, userId, "uploads/" + userId + "/" + UUID.randomUUID() + ".csv"
        );
    }

    private long runCount(UUID workflowId) {
        Long count = jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM workflow_executions WHERE workflow_id = ?", Long.class, workflowId
        );
        return count == null ? 0 : count;
    }

    private JobMessage publishedMessage() {
        ArgumentCaptor<Object> sent = ArgumentCaptor.forClass(Object.class);
        verify(rabbitTemplate).convertAndSend(eq(JobQueues.JOB_EXCHANGE), eq(JobQueues.JOB_ROUTING_KEY), sent.capture());
        return (JobMessage) sent.getValue();
    }

    private void assertNothingPublished() {
        verify(rabbitTemplate, never()).convertAndSend(any(String.class), any(String.class), any(Object.class));
    }
}
