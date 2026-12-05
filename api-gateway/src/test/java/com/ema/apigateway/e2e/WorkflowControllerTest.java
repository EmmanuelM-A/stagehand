package com.ema.apigateway.e2e;

import com.ema.apigateway.support.AbstractPostgresTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end tests for WorkflowController.
 * Requests run through the real servlet stack: Spring Security's filter chain,
 * AuthenticationFilter, the controller, the service, the repositories and Postgres.
 * The class has no test-managed transaction, so every request commits for real.
 */
@AutoConfigureMockMvc
class WorkflowControllerTest extends AbstractPostgresTest {

    private static final String PASSWORD = "P@ssword123";
    private static final String WORKFLOWS = "/api/v1/workflows";
    private static final String UNKNOWN_ID = "11111111-1111-1111-1111-111111111111";
    private static final String ID = "{id}";
    private static final String NEW_NOTIFY_STEPS_BODY =
        "{\"version\":0,\"steps\":[{\"stepType\":\"NOTIFY\",\"config\":\"{\\\"message\\\":\\\"x\\\"}\"}]}";

    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcTemplate jdbcTemplate;

    private record Session(UUID userId, String token) {}

    @AfterEach
    @SuppressWarnings("SqlWithoutWhere")
    void cleanUp() {
        jdbcTemplate.update("DELETE FROM workflow_executions");
        jdbcTemplate.update("DELETE FROM workflow_steps");
        jdbcTemplate.update("DELETE FROM workflows");
        jdbcTemplate.update("DELETE FROM refresh_tokens");
        jdbcTemplate.update("DELETE FROM users");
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
        String token = JsonPath.read(response, "$.data.accessToken");
        String userId = JsonPath.read(response, "$.data.user.id");
        return new Session(UUID.fromString(userId), token);
    }

    private String credentials(String email) {
        return """
            { "email": "%s", "password": "%s" }
            """.formatted(email, PASSWORD);
    }

    private UUID createWorkflow(Session session, String name, int stepCount) throws Exception {
        MvcResult result = mockMvc.perform(authed(post(WORKFLOWS), session)
                .contentType(MediaType.APPLICATION_JSON)
                .content(workflowJson(name, stepCount)))
            .andExpect(status().isCreated())
            .andReturn();

        return UUID.fromString(JsonPath.read(result.getResponse().getContentAsString(), "$.data.id"));
    }

    private MockHttpServletRequestBuilder authed(MockHttpServletRequestBuilder request, Session session) {
        return request.header("Authorization", "Bearer " + session.token());
    }

    private MockHttpServletRequestBuilder request(String method, String path, String body) {
        return switch (method) {
            case "POST" -> post(path).contentType(MediaType.APPLICATION_JSON).content(body);
            case "PATCH" -> patch(path).contentType(MediaType.APPLICATION_JSON).content(body);
            case "PUT" -> put(path).contentType(MediaType.APPLICATION_JSON).content(body);
            case "DELETE" -> delete(path);
            default -> get(path);
        };
    }

    private String workflowJson(String name, int stepCount) {
        String steps = Stream.iterate(0, i -> i + 1)
            .limit(stepCount)
            .map(i -> stepJson(stepTypeForIndex(i), configFor(stepTypeForIndex(i))))
            .collect(Collectors.joining(","));

        return "{\"name\":\"" + name + "\",\"steps\":[" + steps + "]}";
    }

    private String stepJson(String stepType, String config) {
        return "{\"stepType\":\"" + stepType + "\",\"config\":\"" + escape(config) + "\"}";
    }

    private String stepTypeForIndex(int index) {
        return switch (index % 4) {
            case 0 -> "VALIDATE";
            case 1 -> "TRANSFORM";
            case 2 -> "GENERATE_REPORT";
            default -> "NOTIFY";
        };
    }

    private String configFor(String stepType) {
        return switch (stepType) {
            case "VALIDATE" -> "{\"requiredColumns\":[\"date\"]}";
            case "TRANSFORM" -> "{\"operations\":[{\"op\":\"trim\"}]}";
            case "GENERATE_REPORT" -> "{\"groupBy\":\"category\"}";
            default -> "{\"message\":\"done\"}";
        };
    }

    private String renameJson(String newName, int version) {
        return "{\"newName\":\"" + newName + "\",\"version\":" + version + "}";
    }

    private String replaceJson(int version, String... steps) {
        return "{\"version\":" + version + ",\"steps\":[" + String.join(",", steps) + "]}";
    }

    private String keptStepJson(UUID stepId, String stepType, String config) {
        return "{\"id\":\"" + stepId + "\",\"stepType\":\"" + stepType + "\",\"config\":\"" + escape(config) + "\"}";
    }

    private String escape(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private int workflowCount() {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM workflows", Integer.class);
    }

    private int stepCount(UUID workflowId) {
        return jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM workflow_steps WHERE workflow_id = ?", Integer.class, workflowId
        );
    }

    private String storedName(UUID workflowId) {
        return jdbcTemplate.queryForObject("SELECT name FROM workflows WHERE id = ?", String.class, workflowId);
    }

    private int storedVersion(UUID workflowId) {
        return jdbcTemplate.queryForObject("SELECT version FROM workflows WHERE id = ?", Integer.class, workflowId);
    }

    private List<UUID> stepIdsFor(UUID workflowId) {
        return jdbcTemplate.queryForList(
            "SELECT id FROM workflow_steps WHERE workflow_id = ? ORDER BY step_order ASC", UUID.class, workflowId
        );
    }

    private List<UUID> activeStepIdsFor(UUID workflowId) {
        return jdbcTemplate.queryForList(
            "SELECT id FROM workflow_steps WHERE workflow_id = ? AND archived_at IS NULL ORDER BY step_order ASC",
            UUID.class, workflowId
        );
    }

    private boolean isArchived(UUID stepId) {
        return jdbcTemplate.queryForObject(
            "SELECT archived_at IS NOT NULL FROM workflow_steps WHERE id = ?", Boolean.class, stepId
        );
    }

    // Every step row of the workflow, archived ones included, so a test can check that nothing changed.
    private List<String> stepRows(UUID workflowId) {
        return jdbcTemplate.queryForList(
            "SELECT id || ':' || step_order || ':' || step_type || ':' || (archived_at IS NULL) || ':' || CAST(config AS VARCHAR) " +
                "FROM workflow_steps WHERE workflow_id = ? ORDER BY id",
            String.class, workflowId
        );
    }

    private void insertRun(UUID workflowId, String status) {
        jdbcTemplate.update("INSERT INTO workflow_executions (workflow_id, status) VALUES (?, ?)", workflowId, status);
    }

    private Map<UUID, Integer> stepOrdersById(UUID workflowId) {
        return jdbcTemplate.query(
            "SELECT id, step_order FROM workflow_steps WHERE workflow_id = ?",
            rs -> {
                Map<UUID, Integer> orders = new HashMap<>();
                while (rs.next()) {
                    orders.put(rs.getObject("id", UUID.class), rs.getInt("step_order"));
                }
                return orders;
            },
            workflowId
        );
    }

    private String storedConfig(UUID stepId) {
        return jdbcTemplate.queryForObject(
            "SELECT CAST(config AS VARCHAR) FROM workflow_steps WHERE id = ?", String.class, stepId
        );
    }

    // ARGUMENT SOURCES

    private static Stream<Arguments> allEndpoints() {
        return Stream.of(
            arguments("POST", WORKFLOWS, "{\"name\":\"demo\",\"steps\":[{\"stepType\":\"VALIDATE\",\"config\":\"{}\"}]}"),
            arguments("GET", WORKFLOWS, null),
            arguments("GET", WORKFLOWS + "/" + UNKNOWN_ID, null),
            arguments("GET", WORKFLOWS + "/" + UNKNOWN_ID + "/steps", null),
            arguments("GET", WORKFLOWS + "/" + UNKNOWN_ID + "/all-steps", null),
            arguments("PATCH", WORKFLOWS + "/" + UNKNOWN_ID, "{\"newName\":\"x\",\"version\":0}"),
            arguments("PUT", WORKFLOWS + "/" + UNKNOWN_ID + "/steps", NEW_NOTIFY_STEPS_BODY),
            arguments("DELETE", WORKFLOWS + "/" + UNKNOWN_ID, null)
        );
    }

    private static Stream<Arguments> workflowScopedEndpoints(String workflowId) {
        return Stream.of(
            arguments("GET", WORKFLOWS + "/" + workflowId, null),
            arguments("GET", WORKFLOWS + "/" + workflowId + "/steps", null),
            arguments("GET", WORKFLOWS + "/" + workflowId + "/all-steps", null),
            arguments("PATCH", WORKFLOWS + "/" + workflowId, "{\"newName\":\"hijacked\",\"version\":0}"),
            arguments("PUT", WORKFLOWS + "/" + workflowId + "/steps", NEW_NOTIFY_STEPS_BODY),
            arguments("DELETE", WORKFLOWS + "/" + workflowId, null)
        );
    }

    private static Stream<Arguments> unknownWorkflowEndpoints() {
        return workflowScopedEndpoints(UNKNOWN_ID);
    }

    private static Stream<Arguments> nonUuidWorkflowEndpoints() {
        return workflowScopedEndpoints("not-a-uuid");
    }

    private static Stream<Arguments> otherUsersWorkflowEndpoints() {
        return workflowScopedEndpoints(ID);
    }

    private static Stream<Arguments> invalidCreateBodies() {
        return Stream.of(
            arguments("missing-name", "{\"steps\":[{\"stepType\":\"VALIDATE\",\"config\":\"{}\"}]}"),
            arguments("blank-name", "{\"name\":\"   \",\"steps\":[{\"stepType\":\"VALIDATE\",\"config\":\"{}\"}]}"),
            arguments("too-long-name", "{\"name\":\"" + "A".repeat(256) + "\",\"steps\":[{\"stepType\":\"VALIDATE\",\"config\":\"{}\"}]}"),
            arguments("missing-steps", "{\"name\":\"demo\"}"),
            arguments("empty-steps", "{\"name\":\"demo\",\"steps\":[]}"),
            arguments("null-step-element", "{\"name\":\"demo\",\"steps\":[null]}"),
            arguments("missing-step-type", "{\"name\":\"demo\",\"steps\":[{\"config\":\"{}\"}]}"),
            arguments("unknown-step-type", "{\"name\":\"demo\",\"steps\":[{\"stepType\":\"UNKNOWN_TYPE\",\"config\":\"{}\"}]}"),
            arguments("malformed-json", "{\"name\": "),
            arguments("empty-body", "")
        );
    }

    private static Stream<Arguments> invalidStepConfigs() {
        return Stream.of(
            arguments("not-json", "VALIDATE", "not json"),
            arguments("wrong-field-type", "VALIDATE", "{\"maxRows\":\"ten\"}"),
            arguments("zero-max-rows", "VALIDATE", "{\"maxRows\":0}"),
            arguments("unknown-key", "VALIDATE", "{\"requiredColumn\":[\"date\"]}"),
            arguments("blank-required-column", "VALIDATE", "{\"requiredColumns\":[\"  \"]}"),
            arguments("transform-without-config", "TRANSFORM", ""),
            arguments("transform-empty-operations", "TRANSFORM", "{\"operations\":[]}"),
            arguments("transform-unknown-op", "TRANSFORM", "{\"operations\":[{\"op\":\"explode\"}]}"),
            arguments("transform-missing-op", "TRANSFORM", "{\"operations\":[{\"from\":\"a\",\"to\":\"b\"}]}"),
            arguments("transform-rename-without-to", "TRANSFORM", "{\"operations\":[{\"op\":\"renameColumn\",\"from\":\"a\"}]}"),
            arguments("transform-unknown-key-in-op", "TRANSFORM", "{\"operations\":[{\"op\":\"trim\",\"column\":\"a\"}]}"),
            arguments("report-blank-group-by", "GENERATE_REPORT", "{\"groupBy\":\"  \"}"),
            arguments("notify-message-too-long", "NOTIFY", "{\"message\":\"" + "a".repeat(1001) + "\"}")
        );
    }

    private static Stream<Arguments> invalidReplaceBodies() {
        String step = "{\"stepType\":\"VALIDATE\",\"config\":\"{}\"}";
        return Stream.of(
            arguments("missing-version", "{\"steps\":[" + step + "]}"),
            arguments("missing-steps", "{\"version\":0}"),
            arguments("empty-steps", "{\"version\":0,\"steps\":[]}"),
            arguments("null-step-element", "{\"version\":0,\"steps\":[null]}"),
            arguments("missing-step-type", "{\"version\":0,\"steps\":[{\"config\":\"{}\"}]}"),
            arguments("unknown-step-type", "{\"version\":0,\"steps\":[{\"stepType\":\"UNKNOWN_TYPE\",\"config\":\"{}\"}]}"),
            arguments("non-uuid-step-id", "{\"version\":0,\"steps\":[{\"id\":\"nope\",\"stepType\":\"VALIDATE\",\"config\":\"{}\"}]}"),
            arguments("malformed-json", "{\"version\": "),
            arguments("empty-body", "")
        );
    }

    private static Stream<Arguments> activeRunStatuses() {
        return Stream.of(arguments("PENDING"), arguments("RUNNING"));
    }

    private static Stream<Arguments> invalidNewNames() {
        return Stream.of(
            arguments("blank-name", "   "),
            arguments("too-long-name", "A".repeat(256))
        );
    }

    // AUTHENTICATION

    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("allEndpoints")
    void endpoints_without_a_token_should_return_401(String method, String path, String body) throws Exception {
        mockMvc.perform(request(method, path, body)).andExpect(status().isUnauthorized());
    }

    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("allEndpoints")
    void endpoints_with_a_malformed_bearer_token_should_return_401(String method, String path, String body) throws Exception {
        mockMvc.perform(request(method, path, body).header("Authorization", "Bearer not-a-jwt"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void create_without_a_token_should_not_store_a_workflow() throws Exception {
        mockMvc.perform(post(WORKFLOWS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(workflowJson("anonymous", 1)))
            .andExpect(status().isUnauthorized());

        assertThat(workflowCount()).isZero();
    }

    // PATH VARIABLE AND OWNERSHIP

    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("unknownWorkflowEndpoints")
    void unknown_workflow_id_should_return_404(String method, String path, String body) throws Exception {
        Session session = registerAndLogin("workflow-unknown@example.com");

        mockMvc.perform(authed(request(method, path, body), session)).andExpect(status().isNotFound());
    }

    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("nonUuidWorkflowEndpoints")
    void non_uuid_workflow_id_should_return_400(String method, String path, String body) throws Exception {
        Session session = registerAndLogin("workflow-non-uuid@example.com");

        mockMvc.perform(authed(request(method, path, body), session)).andExpect(status().isBadRequest());
    }

    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("otherUsersWorkflowEndpoints")
    void another_users_workflow_should_return_403_and_leave_it_unchanged(String method, String path, String body) throws Exception {
        Session owner = registerAndLogin("workflow-owner@example.com");
        Session intruder = registerAndLogin("workflow-intruder@example.com");
        UUID workflowId = createWorkflow(owner, "owner workflow", 2);
        Map<UUID, Integer> ordersBefore = stepOrdersById(workflowId);

        mockMvc.perform(authed(request(method, path.replace(ID, workflowId.toString()), body), intruder))
            .andExpect(status().isForbidden());

        assertThat(storedName(workflowId)).isEqualTo("owner workflow");
        assertThat(storedVersion(workflowId)).isZero();
        assertThat(stepOrdersById(workflowId)).isEqualTo(ordersBefore);
    }

    // CREATE

    @Test
    void create_should_return_201_and_store_the_workflow_and_its_steps_in_order() throws Exception {
        Session session = registerAndLogin("workflow-create@example.com");

        MvcResult result = mockMvc.perform(authed(post(WORKFLOWS), session)
                .contentType(MediaType.APPLICATION_JSON)
                .content(workflowJson("first workflow", 3)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.id").isNotEmpty())
            .andExpect(jsonPath("$.data.userId").value(session.userId().toString()))
            .andExpect(jsonPath("$.data.name").value("first workflow"))
            .andExpect(jsonPath("$.data.version").value(0))
            .andExpect(jsonPath("$.data.createdAt").isNotEmpty())
            .andReturn();

        UUID workflowId = UUID.fromString(JsonPath.read(result.getResponse().getContentAsString(), "$.data.id"));
        assertThat(storedName(workflowId)).isEqualTo("first workflow");

        List<Map<String, Object>> steps = jdbcTemplate.queryForList(
            "SELECT step_order, step_type FROM workflow_steps WHERE workflow_id = ? ORDER BY step_order ASC", workflowId
        );
        assertThat(steps).extracting(row -> row.get("STEP_ORDER")).containsExactly(0, 1, 2);
        assertThat(steps).extracting(row -> row.get("STEP_TYPE")).containsExactly("VALIDATE", "TRANSFORM", "GENERATE_REPORT");
    }

    @Test
    void create_with_more_steps_than_the_insert_batch_size_should_store_every_step_in_order() throws Exception {
        Session session = registerAndLogin("workflow-create-many@example.com");

        UUID workflowId = createWorkflow(session, "many-step workflow", 120);

        List<Integer> orders = jdbcTemplate.queryForList(
            "SELECT step_order FROM workflow_steps WHERE workflow_id = ? ORDER BY step_order ASC", Integer.class, workflowId
        );
        assertThat(orders).containsExactlyElementsOf(Stream.iterate(0, i -> i + 1).limit(120).toList());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidCreateBodies")
    void create_with_an_invalid_body_should_return_400_and_store_nothing(String label, String body) throws Exception {
        Session session = registerAndLogin("workflow-create-invalid@example.com");

        mockMvc.perform(authed(post(WORKFLOWS), session)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
            .andExpect(status().isBadRequest());

        assertThat(workflowCount()).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM workflow_steps", Integer.class)).isZero();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidStepConfigs")
    void create_with_an_invalid_step_config_should_return_400_and_store_nothing(
        String label, String stepType, String config
    ) throws Exception {
        Session session = registerAndLogin("workflow-create-invalid-config@example.com");
        String body = "{\"name\":\"demo\",\"steps\":["
            + stepJson("VALIDATE", configFor("VALIDATE")) + ","
            + stepJson(stepType, config) + "]}";

        mockMvc.perform(authed(post(WORKFLOWS), session)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
            .andExpect(status().isBadRequest());

        assertThat(workflowCount()).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM workflow_steps", Integer.class)).isZero();
    }

    @Test
    void create_without_config_on_steps_with_only_optional_settings_should_return_201() throws Exception {
        Session session = registerAndLogin("workflow-create-no-config@example.com");
        String body = "{\"name\":\"demo\",\"steps\":["
            + "{\"stepType\":\"VALIDATE\"},"
            + "{\"stepType\":\"GENERATE_REPORT\"},"
            + "{\"stepType\":\"NOTIFY\"}]}";

        mockMvc.perform(authed(post(WORKFLOWS), session)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
            .andExpect(status().isCreated());

        assertThat(workflowCount()).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM workflow_steps", Integer.class)).isEqualTo(3);
    }

    @Test
    void create_should_ignore_owner_and_workflow_ids_sent_in_the_body() throws Exception {
        Session caller = registerAndLogin("workflow-create-caller@example.com");
        Session other = registerAndLogin("workflow-create-other@example.com");
        UUID othersWorkflowId = createWorkflow(other, "other workflow", 1);

        String body = "{\"userId\":\"" + other.userId() + "\",\"name\":\"caller-owned\",\"steps\":[" +
            "{\"workflowId\":\"" + othersWorkflowId + "\",\"stepType\":\"VALIDATE\",\"config\":\"{}\"}]}";

        MvcResult result = mockMvc.perform(authed(post(WORKFLOWS), caller)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
            .andExpect(status().isCreated())
            .andReturn();

        UUID workflowId = UUID.fromString(JsonPath.read(result.getResponse().getContentAsString(), "$.data.id"));
        UUID storedOwner = jdbcTemplate.queryForObject("SELECT user_id FROM workflows WHERE id = ?", UUID.class, workflowId);
        assertThat(storedOwner).isEqualTo(caller.userId());
        assertThat(stepCount(workflowId)).isEqualTo(1);
        assertThat(stepCount(othersWorkflowId)).isEqualTo(1);
    }

    // GET ONE

    @Test
    void owner_get_workflow_should_return_200_with_its_fields() throws Exception {
        Session session = registerAndLogin("workflow-get@example.com");
        UUID workflowId = createWorkflow(session, "visible workflow", 2);

        mockMvc.perform(authed(get(WORKFLOWS + "/{id}", workflowId), session))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.id").value(workflowId.toString()))
            .andExpect(jsonPath("$.data.userId").value(session.userId().toString()))
            .andExpect(jsonPath("$.data.name").value("visible workflow"))
            .andExpect(jsonPath("$.data.version").value(0))
            .andExpect(jsonPath("$.data.createdAt").isNotEmpty());
    }

    // LIST

    @Test
    void list_should_return_only_the_callers_workflows() throws Exception {
        Session alice = registerAndLogin("workflow-list-alice@example.com");
        Session bob = registerAndLogin("workflow-list-bob@example.com");
        createWorkflow(alice, "alice workflow", 1);
        createWorkflow(bob, "bob workflow", 1);

        mockMvc.perform(authed(get(WORKFLOWS), alice))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content.length()").value(1))
            .andExpect(jsonPath("$.data.content[0].name").value("alice workflow"))
            .andExpect(jsonPath("$.data.content[0].userId").value(alice.userId().toString()))
            .andExpect(jsonPath("$.data.page.totalElements").value(1));
    }

    @Test
    void list_should_page_through_the_callers_workflows() throws Exception {
        Session session = registerAndLogin("workflow-list-pages@example.com");
        createWorkflow(session, "w1", 1);
        createWorkflow(session, "w2", 1);
        createWorkflow(session, "w3", 1);

        MvcResult first = mockMvc.perform(authed(get(WORKFLOWS), session).param("page", "0").param("size", "2"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content.length()").value(2))
            .andExpect(jsonPath("$.data.page.totalElements").value(3))
            .andReturn();

        MvcResult second = mockMvc.perform(authed(get(WORKFLOWS), session).param("page", "1").param("size", "2"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content.length()").value(1))
            .andExpect(jsonPath("$.data.page.totalElements").value(3))
            .andReturn();

        List<String> names = new ArrayList<>(JsonPath.read(first.getResponse().getContentAsString(), "$.data.content[*].name"));
        names.addAll(JsonPath.read(second.getResponse().getContentAsString(), "$.data.content[*].name"));
        assertThat(names).containsExactlyInAnyOrder("w1", "w2", "w3");
    }

    @Test
    void list_without_paging_params_should_default_to_a_page_of_10() throws Exception {
        Session session = registerAndLogin("workflow-list-default@example.com");
        for (int i = 0; i < 12; i++) {
            createWorkflow(session, "w" + i, 1);
        }

        mockMvc.perform(authed(get(WORKFLOWS), session))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content.length()").value(10))
            .andExpect(jsonPath("$.data.page.totalElements").value(12));
    }

    @Test
    void list_for_a_user_with_no_workflows_should_return_200_and_an_empty_page() throws Exception {
        Session session = registerAndLogin("workflow-list-empty@example.com");

        mockMvc.perform(authed(get(WORKFLOWS), session))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content.length()").value(0))
            .andExpect(jsonPath("$.data.page.totalElements").value(0));
    }

    // LIST STEPS

    @Test
    void list_steps_should_return_the_workflows_steps_ordered_by_step_order() throws Exception {
        Session session = registerAndLogin("workflow-steps@example.com");
        UUID workflowId = createWorkflow(session, "three steps", 3);
        createWorkflow(session, "other steps", 2);

        mockMvc.perform(authed(get(WORKFLOWS + "/{id}/steps", workflowId), session))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content.length()").value(3))
            .andExpect(jsonPath("$.data.page.totalElements").value(3))
            .andExpect(jsonPath("$.data.content[0].stepOrder").value(0))
            .andExpect(jsonPath("$.data.content[0].stepType").value("VALIDATE"))
            .andExpect(jsonPath("$.data.content[1].stepOrder").value(1))
            .andExpect(jsonPath("$.data.content[1].stepType").value("TRANSFORM"))
            .andExpect(jsonPath("$.data.content[2].stepOrder").value(2))
            .andExpect(jsonPath("$.data.content[2].stepType").value("GENERATE_REPORT"));
    }

    @Test
    void list_steps_should_page_through_the_steps_in_order() throws Exception {
        Session session = registerAndLogin("workflow-steps-pages@example.com");
        UUID workflowId = createWorkflow(session, "paged steps", 5);

        mockMvc.perform(authed(get(WORKFLOWS + "/{id}/steps", workflowId), session).param("page", "1").param("size", "2"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content.length()").value(2))
            .andExpect(jsonPath("$.data.page.totalElements").value(5))
            .andExpect(jsonPath("$.data.content[0].stepOrder").value(2))
            .andExpect(jsonPath("$.data.content[1].stepOrder").value(3));

        mockMvc.perform(authed(get(WORKFLOWS + "/{id}/steps", workflowId), session).param("page", "2").param("size", "2"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content.length()").value(1))
            .andExpect(jsonPath("$.data.content[0].stepOrder").value(4));
    }

    @Test
    void a_page_should_carry_its_metadata_under_page() throws Exception {
        Session session = registerAndLogin("workflow-page-shape@example.com");
        UUID workflowId = createWorkflow(session, "page shape", 5);

        mockMvc.perform(authed(get(WORKFLOWS + "/{id}/steps", workflowId), session).param("page", "1").param("size", "2"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.page.size").value(2))
            .andExpect(jsonPath("$.data.page.number").value(1))
            .andExpect(jsonPath("$.data.page.totalElements").value(5))
            .andExpect(jsonPath("$.data.page.totalPages").value(3))
            .andExpect(jsonPath("$.data.pageable").doesNotExist())
            .andExpect(jsonPath("$.data.totalElements").doesNotExist());
    }

    // LIST ALL STEPS

    @Test
    void list_all_steps_should_return_every_step_in_order_as_a_plain_list() throws Exception {
        Session session = registerAndLogin("workflow-all-steps@example.com");
        UUID workflowId = createWorkflow(session, "many steps", 12);
        createWorkflow(session, "other steps", 2);
        List<UUID> stepIds = stepIdsFor(workflowId);

        mockMvc.perform(authed(get(WORKFLOWS + "/{id}/all-steps", workflowId), session))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.length()").value(12))
            .andExpect(jsonPath("$.data[0].id").value(stepIds.get(0).toString()))
            .andExpect(jsonPath("$.data[0].stepOrder").value(0))
            .andExpect(jsonPath("$.data[0].stepType").value("VALIDATE"))
            .andExpect(jsonPath("$.data[0].config").exists())
            .andExpect(jsonPath("$.data[11].stepOrder").value(11))
            .andExpect(jsonPath("$.data[11].id").value(stepIds.get(11).toString()));
    }

    @Test
    void list_all_steps_should_leave_out_archived_steps() throws Exception {
        Session session = registerAndLogin("workflow-all-steps-archived@example.com");
        UUID workflowId = createWorkflow(session, "archived", 2);
        UUID kept = stepIdsFor(workflowId).get(0);

        mockMvc.perform(authed(put(WORKFLOWS + "/{id}/steps", workflowId), session)
                .contentType(MediaType.APPLICATION_JSON)
                .content(replaceJson(0, keptStepJson(kept, "VALIDATE", configFor("VALIDATE")))))
            .andExpect(status().isOk());

        mockMvc.perform(authed(get(WORKFLOWS + "/{id}/all-steps", workflowId), session))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.length()").value(1))
            .andExpect(jsonPath("$.data[0].id").value(kept.toString()));
    }

    // RENAME

    @Test
    void rename_should_return_200_persist_the_new_name_and_bump_the_version() throws Exception {
        Session session = registerAndLogin("workflow-rename@example.com");
        UUID workflowId = createWorkflow(session, "old name", 1);

        mockMvc.perform(authed(patch(WORKFLOWS + "/{id}", workflowId), session)
                .contentType(MediaType.APPLICATION_JSON)
                .content(renameJson("new name", 0)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.id").value(workflowId.toString()))
            .andExpect(jsonPath("$.data.name").value("new name"))
            .andExpect(jsonPath("$.data.version").value(1));

        assertThat(storedName(workflowId)).isEqualTo("new name");
        assertThat(storedVersion(workflowId)).isEqualTo(1);
    }

    @Test
    void renaming_twice_should_bump_the_version_each_time() throws Exception {
        Session session = registerAndLogin("workflow-rename-twice@example.com");
        UUID workflowId = createWorkflow(session, "v0", 1);

        List<String> names = List.of("v1", "v2");
        for (int version = 0; version < names.size(); version++) {
            mockMvc.perform(authed(patch(WORKFLOWS + "/{id}", workflowId), session)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(renameJson(names.get(version), version)))
                .andExpect(status().isOk());
        }

        assertThat(storedName(workflowId)).isEqualTo("v2");
        assertThat(storedVersion(workflowId)).isEqualTo(2);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidNewNames")
    void rename_with_an_invalid_name_should_return_400_and_leave_the_workflow_unchanged(String label, String newName) throws Exception {
        Session session = registerAndLogin("workflow-rename-invalid@example.com");
        UUID workflowId = createWorkflow(session, "keep me", 1);

        mockMvc.perform(authed(patch(WORKFLOWS + "/{id}", workflowId), session)
                .contentType(MediaType.APPLICATION_JSON)
                .content(renameJson(newName, 0)))
            .andExpect(status().isBadRequest());

        assertThat(storedName(workflowId)).isEqualTo("keep me");
        assertThat(storedVersion(workflowId)).isZero();
    }

    @Test
    void patch_without_a_new_name_should_return_200_and_keep_the_name() throws Exception {
        Session session = registerAndLogin("workflow-patch-empty@example.com");
        UUID workflowId = createWorkflow(session, "original", 1);

        mockMvc.perform(authed(patch(WORKFLOWS + "/{id}", workflowId), session)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"version\":0}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.name").value("original"));

        assertThat(storedName(workflowId)).isEqualTo("original");
    }

    @Test
    void rename_with_a_stale_version_should_return_409_and_keep_the_name() throws Exception {
        Session session = registerAndLogin("workflow-rename-stale@example.com");
        UUID workflowId = createWorkflow(session, "original", 1);
        mockMvc.perform(authed(patch(WORKFLOWS + "/{id}", workflowId), session)
                .contentType(MediaType.APPLICATION_JSON)
                .content(renameJson("first", 0)))
            .andExpect(status().isOk());

        mockMvc.perform(authed(patch(WORKFLOWS + "/{id}", workflowId), session)
                .contentType(MediaType.APPLICATION_JSON)
                .content(renameJson("stale", 0)))
            .andExpect(status().isConflict());

        assertThat(storedName(workflowId)).isEqualTo("first");
        assertThat(storedVersion(workflowId)).isEqualTo(1);
    }

    @Test
    void rename_without_a_version_should_return_400_and_keep_the_name() throws Exception {
        Session session = registerAndLogin("workflow-rename-no-version@example.com");
        UUID workflowId = createWorkflow(session, "original", 1);

        mockMvc.perform(authed(patch(WORKFLOWS + "/{id}", workflowId), session)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"newName\":\"changed\"}"))
            .andExpect(status().isBadRequest());

        assertThat(storedName(workflowId)).isEqualTo("original");
        assertThat(storedVersion(workflowId)).isZero();
    }

    @Test
    void patch_with_malformed_json_should_return_400_and_keep_the_name() throws Exception {
        Session session = registerAndLogin("workflow-patch-malformed@example.com");
        UUID workflowId = createWorkflow(session, "original", 1);

        mockMvc.perform(authed(patch(WORKFLOWS + "/{id}", workflowId), session)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"newName\": "))
            .andExpect(status().isBadRequest());

        assertThat(storedName(workflowId)).isEqualTo("original");
    }

    // REPLACE STEPS

    @Test
    void reordering_steps_should_return_200_keep_their_ids_and_return_them_in_the_new_order() throws Exception {
        Session session = registerAndLogin("workflow-steps-reorder@example.com");
        UUID workflowId = createWorkflow(session, "reorder", 2);
        List<UUID> stepIds = stepIdsFor(workflowId);
        UUID validate = stepIds.get(0);
        UUID transform = stepIds.get(1);

        mockMvc.perform(authed(put(WORKFLOWS + "/{id}/steps", workflowId), session)
                .contentType(MediaType.APPLICATION_JSON)
                .content(replaceJson(0,
                    keptStepJson(transform, "TRANSFORM", configFor("TRANSFORM")),
                    keptStepJson(validate, "VALIDATE", configFor("VALIDATE"))
                )))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.length()").value(2))
            .andExpect(jsonPath("$.data[0].id").value(transform.toString()))
            .andExpect(jsonPath("$.data[0].stepOrder").value(0))
            .andExpect(jsonPath("$.data[0].stepType").value("TRANSFORM"))
            .andExpect(jsonPath("$.data[0].config").exists())
            .andExpect(jsonPath("$.data[1].id").value(validate.toString()))
            .andExpect(jsonPath("$.data[1].stepOrder").value(1));

        assertThat(stepOrdersById(workflowId)).containsOnly(Map.entry(transform, 0), Map.entry(validate, 1));
        assertThat(storedVersion(workflowId)).isEqualTo(1);
    }

    @Test
    void changing_only_a_steps_config_should_persist_it_and_keep_every_order() throws Exception {
        Session session = registerAndLogin("workflow-steps-config@example.com");
        UUID workflowId = createWorkflow(session, "config only", 2);
        Map<UUID, Integer> ordersBefore = stepOrdersById(workflowId);
        List<UUID> stepIds = stepIdsFor(workflowId);

        mockMvc.perform(authed(put(WORKFLOWS + "/{id}/steps", workflowId), session)
                .contentType(MediaType.APPLICATION_JSON)
                .content(replaceJson(0,
                    keptStepJson(stepIds.get(0), "VALIDATE", "{\"requiredColumns\":[\"updated-cfg\"]}"),
                    keptStepJson(stepIds.get(1), "TRANSFORM", configFor("TRANSFORM"))
                )))
            .andExpect(status().isOk());

        assertThat(storedConfig(stepIds.get(0))).contains("updated-cfg");
        assertThat(stepOrdersById(workflowId)).isEqualTo(ordersBefore);
    }

    @Test
    void adding_and_removing_steps_should_archive_the_removed_ones_and_list_only_active_steps() throws Exception {
        Session session = registerAndLogin("workflow-steps-add-remove@example.com");
        UUID workflowId = createWorkflow(session, "add and remove", 2);
        List<UUID> stepIds = stepIdsFor(workflowId);
        UUID validate = stepIds.get(0);
        UUID transform = stepIds.get(1);

        mockMvc.perform(authed(put(WORKFLOWS + "/{id}/steps", workflowId), session)
                .contentType(MediaType.APPLICATION_JSON)
                .content(replaceJson(0,
                    keptStepJson(validate, "VALIDATE", configFor("VALIDATE")),
                    stepJson("NOTIFY", configFor("NOTIFY"))
                )))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.length()").value(2))
            .andExpect(jsonPath("$.data[1].stepType").value("NOTIFY"));

        assertThat(stepCount(workflowId)).isEqualTo(3);
        assertThat(isArchived(transform)).isTrue();
        assertThat(isArchived(validate)).isFalse();

        mockMvc.perform(authed(get(WORKFLOWS + "/{id}/steps", workflowId), session))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.page.totalElements").value(2))
            .andExpect(jsonPath("$.data.content[0].id").value(validate.toString()))
            .andExpect(jsonPath("$.data.content[1].stepType").value("NOTIFY"));
    }

    @Test
    void changing_a_steps_type_should_archive_it_and_add_a_new_step() throws Exception {
        Session session = registerAndLogin("workflow-steps-type-change@example.com");
        UUID workflowId = createWorkflow(session, "type change", 1);
        UUID original = stepIdsFor(workflowId).get(0);

        mockMvc.perform(authed(put(WORKFLOWS + "/{id}/steps", workflowId), session)
                .contentType(MediaType.APPLICATION_JSON)
                .content(replaceJson(0, keptStepJson(original, "NOTIFY", configFor("NOTIFY")))))
            .andExpect(status().isOk());

        assertThat(isArchived(original)).isTrue();
        List<UUID> active = activeStepIdsFor(workflowId);
        assertThat(active).hasSize(1).doesNotContain(original);
    }

    @Test
    void a_stale_version_should_return_409_and_change_nothing() throws Exception {
        Session session = registerAndLogin("workflow-steps-stale@example.com");
        UUID workflowId = createWorkflow(session, "stale", 2);
        mockMvc.perform(authed(patch(WORKFLOWS + "/{id}", workflowId), session)
                .contentType(MediaType.APPLICATION_JSON)
                .content(renameJson("renamed", 0)))
            .andExpect(status().isOk());
        List<String> rowsBefore = stepRows(workflowId);

        mockMvc.perform(authed(put(WORKFLOWS + "/{id}/steps", workflowId), session)
                .contentType(MediaType.APPLICATION_JSON)
                .content(replaceJson(0, stepJson("NOTIFY", configFor("NOTIFY")))))
            .andExpect(status().isConflict());

        assertThat(stepRows(workflowId)).isEqualTo(rowsBefore);
        assertThat(storedVersion(workflowId)).isEqualTo(1);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("activeRunStatuses")
    void replacing_steps_while_a_run_is_active_should_return_409_and_change_nothing(String runStatus) throws Exception {
        Session session = registerAndLogin("workflow-steps-active-run@example.com");
        UUID workflowId = createWorkflow(session, "active run", 2);
        insertRun(workflowId, runStatus);
        List<String> rowsBefore = stepRows(workflowId);

        mockMvc.perform(authed(put(WORKFLOWS + "/{id}/steps", workflowId), session)
                .contentType(MediaType.APPLICATION_JSON)
                .content(replaceJson(0, stepJson("NOTIFY", configFor("NOTIFY")))))
            .andExpect(status().isConflict());

        assertThat(stepRows(workflowId)).isEqualTo(rowsBefore);
        assertThat(storedVersion(workflowId)).isZero();
    }

    @Test
    void replacing_steps_after_runs_have_finished_should_return_200() throws Exception {
        Session session = registerAndLogin("workflow-steps-finished-runs@example.com");
        UUID workflowId = createWorkflow(session, "finished runs", 1);
        insertRun(workflowId, "COMPLETED");
        insertRun(workflowId, "FAILED");
        insertRun(workflowId, "CANCELLED");

        mockMvc.perform(authed(put(WORKFLOWS + "/{id}/steps", workflowId), session)
                .contentType(MediaType.APPLICATION_JSON)
                .content(replaceJson(0, stepJson("NOTIFY", configFor("NOTIFY")))))
            .andExpect(status().isOk());

        assertThat(activeStepIdsFor(workflowId)).hasSize(1);
    }

    @Test
    void an_invalid_step_config_should_return_400_and_change_nothing() throws Exception {
        Session session = registerAndLogin("workflow-steps-invalid-config@example.com");
        UUID workflowId = createWorkflow(session, "invalid config", 2);
        List<UUID> stepIds = stepIdsFor(workflowId);
        List<String> rowsBefore = stepRows(workflowId);

        mockMvc.perform(authed(put(WORKFLOWS + "/{id}/steps", workflowId), session)
                .contentType(MediaType.APPLICATION_JSON)
                .content(replaceJson(0,
                    keptStepJson(stepIds.get(1), "TRANSFORM", configFor("TRANSFORM")),
                    keptStepJson(stepIds.get(0), "VALIDATE", "{\"maxRows\":0}")
                )))
            .andExpect(status().isBadRequest());

        assertThat(stepRows(workflowId)).isEqualTo(rowsBefore);
        assertThat(storedVersion(workflowId)).isZero();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidReplaceBodies")
    void an_invalid_replace_body_should_return_400_and_change_nothing(String label, String body) throws Exception {
        Session session = registerAndLogin("workflow-steps-invalid-body@example.com");
        UUID workflowId = createWorkflow(session, "invalid body", 1);
        List<String> rowsBefore = stepRows(workflowId);

        mockMvc.perform(authed(put(WORKFLOWS + "/{id}/steps", workflowId), session)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
            .andExpect(status().isBadRequest());

        assertThat(stepRows(workflowId)).isEqualTo(rowsBefore);
        assertThat(storedVersion(workflowId)).isZero();
    }

    @Test
    void a_step_from_another_workflow_should_return_404_and_change_neither_workflow() throws Exception {
        Session session = registerAndLogin("workflow-steps-foreign@example.com");
        UUID targetId = createWorkflow(session, "target", 1);
        UUID otherId = createWorkflow(session, "other", 1);
        UUID foreignStepId = stepIdsFor(otherId).get(0);
        List<String> targetBefore = stepRows(targetId);
        List<String> otherBefore = stepRows(otherId);

        mockMvc.perform(authed(put(WORKFLOWS + "/{id}/steps", targetId), session)
                .contentType(MediaType.APPLICATION_JSON)
                .content(replaceJson(0, keptStepJson(foreignStepId, "VALIDATE", configFor("VALIDATE")))))
            .andExpect(status().isNotFound());

        assertThat(stepRows(targetId)).isEqualTo(targetBefore);
        assertThat(stepRows(otherId)).isEqualTo(otherBefore);
    }

    @Test
    void an_unknown_step_should_return_404_and_change_nothing() throws Exception {
        Session session = registerAndLogin("workflow-steps-unknown@example.com");
        UUID workflowId = createWorkflow(session, "unknown step", 2);
        List<UUID> stepIds = stepIdsFor(workflowId);
        List<String> rowsBefore = stepRows(workflowId);

        mockMvc.perform(authed(put(WORKFLOWS + "/{id}/steps", workflowId), session)
                .contentType(MediaType.APPLICATION_JSON)
                .content(replaceJson(0,
                    keptStepJson(stepIds.get(1), "TRANSFORM", configFor("TRANSFORM")),
                    keptStepJson(UUID.fromString(UNKNOWN_ID), "VALIDATE", configFor("VALIDATE"))
                )))
            .andExpect(status().isNotFound());

        assertThat(stepRows(workflowId)).isEqualTo(rowsBefore);
    }

    @Test
    void an_archived_step_should_return_404_and_change_nothing() throws Exception {
        Session session = registerAndLogin("workflow-steps-archived@example.com");
        UUID workflowId = createWorkflow(session, "archived step", 1);
        UUID original = stepIdsFor(workflowId).get(0);

        mockMvc.perform(authed(put(WORKFLOWS + "/{id}/steps", workflowId), session)
                .contentType(MediaType.APPLICATION_JSON)
                .content(replaceJson(0, stepJson("NOTIFY", configFor("NOTIFY")))))
            .andExpect(status().isOk());
        List<String> rowsBefore = stepRows(workflowId);

        mockMvc.perform(authed(put(WORKFLOWS + "/{id}/steps", workflowId), session)
                .contentType(MediaType.APPLICATION_JSON)
                .content(replaceJson(1, keptStepJson(original, "VALIDATE", configFor("VALIDATE")))))
            .andExpect(status().isNotFound());

        assertThat(stepRows(workflowId)).isEqualTo(rowsBefore);
        assertThat(storedVersion(workflowId)).isEqualTo(1);
    }

    @Test
    void a_step_listed_twice_should_return_400_and_change_nothing() throws Exception {
        Session session = registerAndLogin("workflow-steps-duplicate@example.com");
        UUID workflowId = createWorkflow(session, "duplicate", 1);
        UUID stepId = stepIdsFor(workflowId).get(0);
        List<String> rowsBefore = stepRows(workflowId);

        mockMvc.perform(authed(put(WORKFLOWS + "/{id}/steps", workflowId), session)
                .contentType(MediaType.APPLICATION_JSON)
                .content(replaceJson(0,
                    keptStepJson(stepId, "VALIDATE", configFor("VALIDATE")),
                    keptStepJson(stepId, "VALIDATE", configFor("VALIDATE"))
                )))
            .andExpect(status().isBadRequest());

        assertThat(stepRows(workflowId)).isEqualTo(rowsBefore);
    }

    // DELETE

    @Test
    void owner_delete_should_return_204_and_remove_only_that_workflow_and_its_steps() throws Exception {
        Session session = registerAndLogin("workflow-delete@example.com");
        UUID doomedId = createWorkflow(session, "delete me", 2);
        UUID keptId = createWorkflow(session, "keep me", 2);

        MvcResult result = mockMvc.perform(authed(delete(WORKFLOWS + "/{id}", doomedId), session))
            .andExpect(status().isNoContent())
            .andReturn();

        assertThat(result.getResponse().getContentAsString()).isEmpty();

        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM workflows WHERE id = ?", Integer.class, doomedId)).isZero();
        assertThat(stepCount(doomedId)).isZero();
        assertThat(storedName(keptId)).isEqualTo("keep me");
        assertThat(stepCount(keptId)).isEqualTo(2);
    }

    @Test
    void deleting_the_same_workflow_twice_should_return_204_then_404() throws Exception {
        Session session = registerAndLogin("workflow-delete-twice@example.com");
        UUID workflowId = createWorkflow(session, "twice", 1);

        mockMvc.perform(authed(delete(WORKFLOWS + "/{id}", workflowId), session))
            .andExpect(status().isNoContent());

        mockMvc.perform(authed(delete(WORKFLOWS + "/{id}", workflowId), session))
            .andExpect(status().isNotFound());
    }

    // LIFECYCLE

    @Test
    void full_lifecycle_create_get_rename_reorder_list_steps_delete_then_get_404() throws Exception {
        Session session = registerAndLogin("workflow-lifecycle@example.com");
        UUID workflowId = createWorkflow(session, "lifecycle", 2);

        mockMvc.perform(authed(get(WORKFLOWS + "/{id}", workflowId), session))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.name").value("lifecycle"));

        mockMvc.perform(authed(patch(WORKFLOWS + "/{id}", workflowId), session)
                .contentType(MediaType.APPLICATION_JSON)
                .content(renameJson("renamed lifecycle", 0)))
            .andExpect(status().isOk());

        List<UUID> stepIds = stepIdsFor(workflowId);
        mockMvc.perform(authed(put(WORKFLOWS + "/{id}/steps", workflowId), session)
                .contentType(MediaType.APPLICATION_JSON)
                .content(replaceJson(1,
                    keptStepJson(stepIds.get(1), "TRANSFORM", configFor("TRANSFORM")),
                    keptStepJson(stepIds.get(0), "VALIDATE", configFor("VALIDATE"))
                )))
            .andExpect(status().isOk());

        mockMvc.perform(authed(get(WORKFLOWS + "/{id}/steps", workflowId), session))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content[0].stepType").value("TRANSFORM"))
            .andExpect(jsonPath("$.data.content[1].stepType").value("VALIDATE"));

        mockMvc.perform(authed(get(WORKFLOWS + "/{id}", workflowId), session))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.name").value("renamed lifecycle"));

        mockMvc.perform(authed(delete(WORKFLOWS + "/{id}", workflowId), session))
            .andExpect(status().isNoContent());

        mockMvc.perform(authed(get(WORKFLOWS + "/{id}", workflowId), session))
            .andExpect(status().isNotFound());

        assertThat(workflowCount()).isZero();
    }
}
