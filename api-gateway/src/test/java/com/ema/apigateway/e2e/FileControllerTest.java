package com.ema.apigateway.e2e;

import com.ema.apigateway.support.AbstractStorageTest;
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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.RequestBuilder;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;
import software.amazon.awssdk.services.s3.S3Client;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end tests for FileController. Requests run through the real servlet stack, Postgres and a MinIO
 * container. The class has no test-managed transaction, so every request commits for real.
 */
@AutoConfigureMockMvc
class FileControllerTest extends AbstractStorageTest {

    private static final String PASSWORD = "P@ssword123";
    private static final String FILES = "/api/v1/files";
    private static final String UNKNOWN_ID = "11111111-1111-1111-1111-111111111111";
    private static final String CSV_BODY = "date,amount\n2026-01-01,10\n";
    private static final HttpClient HTTP_CLIENT = HttpClient.newHttpClient();

    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private S3Client s3Client;

    private record Session(UUID userId, String token) {}

    @AfterEach
    @SuppressWarnings("SqlWithoutWhere")
    void cleanUp() {
        jdbcTemplate.update("DELETE FROM file_metadata");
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

    private static MockMultipartFile csv(String filename) {
        return new MockMultipartFile("file", filename, "text/csv", CSV_BODY.getBytes(StandardCharsets.UTF_8));
    }

    private <T extends AbstractMockHttpServletRequestBuilder<?>> T authed(T request, Session session) {
        request.header("Authorization", "Bearer " + session.token());
        return request;
    }

    private MockMultipartHttpServletRequestBuilder uploadRequest(MockMultipartFile file) {
        return multipart(FILES).file(file);
    }

    private UUID uploadFile(Session session, String filename) throws Exception {
        MvcResult result = mockMvc.perform(authed(uploadRequest(csv(filename)), session))
            .andExpect(status().isCreated())
            .andReturn();

        return UUID.fromString(JsonPath.read(result.getResponse().getContentAsString(), "$.data.id"));
    }

    private int fileCount() {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM file_metadata", Integer.class);
    }

    private String storageKey(UUID fileId) {
        return jdbcTemplate.queryForObject(
            "SELECT storage_key FROM file_metadata WHERE id = ?", String.class, fileId
        );
    }

    private int objectCountForUser(UUID userId) {
        return s3Client.listObjectsV2(b -> b.bucket(BUCKET).prefix("uploads/" + userId + "/")).keyCount();
    }

    private String downloadUrl(Session session, UUID fileId) throws Exception {
        MvcResult result = mockMvc.perform(authed(get(FILES + "/" + fileId + "/download"), session))
            .andExpect(status().isOk())
            .andReturn();

        return JsonPath.read(result.getResponse().getContentAsString(), "$.data.url");
    }

    private static HttpResponse<String> fetch(String url) throws Exception {
        return HTTP_CLIENT.send(HttpRequest.newBuilder(URI.create(url)).GET().build(), HttpResponse.BodyHandlers.ofString());
    }

    // ARGUMENT SOURCES

    private static Stream<Arguments> allEndpoints() {
        return Stream.of(
            arguments("POST", FILES),
            arguments("GET", FILES),
            arguments("GET", FILES + "/" + UNKNOWN_ID),
            arguments("GET", FILES + "/" + UNKNOWN_ID + "/download")
        );
    }

    private static Stream<Arguments> invalidUploads() {
        return Stream.of(
            arguments("empty-file", multipart(FILES).file(new MockMultipartFile("file", "data.csv", "text/csv", new byte[0]))),
            arguments("not-a-csv", multipart(FILES).file(csv("data.txt"))),
            arguments("missing-file-part", multipart(FILES))
        );
    }

    // AUTHENTICATION

    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("allEndpoints")
    void endpoints_without_a_token_should_return_401(String method, String path) throws Exception {
        RequestBuilder request = method.equals("POST") ? multipart(path).file(csv("data.csv")) : (RequestBuilder) get(path);

        mockMvc.perform(request).andExpect(status().isUnauthorized());

        assertThat(fileCount()).isZero();
    }

    // UPLOAD

    @Test
    void upload_should_return_201_and_store_the_object_and_its_metadata() throws Exception {
        Session session = registerAndLogin("file-upload@example.com");

        MvcResult result = mockMvc.perform(authed(uploadRequest(csv("data.csv")), session))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.id").isNotEmpty())
            .andExpect(jsonPath("$.data.userId").value(session.userId().toString()))
            .andExpect(jsonPath("$.data.originalFilename").value("data.csv"))
            .andExpect(jsonPath("$.data.contentType").value("text/csv"))
            .andExpect(jsonPath("$.data.uploadedAt").isNotEmpty())
            .andExpect(jsonPath("$.data.storageKey").doesNotExist())
            .andReturn();

        UUID fileId = UUID.fromString(JsonPath.read(result.getResponse().getContentAsString(), "$.data.id"));
        String stored = s3Client.getObjectAsBytes(b -> b.bucket(BUCKET).key(storageKey(fileId)))
            .asString(StandardCharsets.UTF_8);
        assertThat(stored).isEqualTo(CSV_BODY);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidUploads")
    void upload_with_an_invalid_file_should_return_400_and_store_nothing(
        String label, MockMultipartHttpServletRequestBuilder request
    ) throws Exception {
        Session session = registerAndLogin("file-invalid-" + label + "@example.com");

        mockMvc.perform(authed(request, session)).andExpect(status().isBadRequest());

        assertThat(fileCount()).isZero();
        assertThat(objectCountForUser(session.userId())).isZero();
    }

    // LIST

    @Test
    void list_should_return_only_the_callers_files() throws Exception {
        Session alice = registerAndLogin("file-list-alice@example.com");
        Session bob = registerAndLogin("file-list-bob@example.com");
        uploadFile(alice, "alice.csv");
        uploadFile(bob, "bob.csv");

        mockMvc.perform(authed(get(FILES), alice))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content.length()").value(1))
            .andExpect(jsonPath("$.data.content[0].originalFilename").value("alice.csv"))
            .andExpect(jsonPath("$.data.page.totalElements").value(1));
    }

    // GET

    @Test
    void owner_get_file_should_return_200_with_its_fields() throws Exception {
        Session session = registerAndLogin("file-get@example.com");
        UUID fileId = uploadFile(session, "data.csv");

        mockMvc.perform(authed(get(FILES + "/" + fileId), session))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.id").value(fileId.toString()))
            .andExpect(jsonPath("$.data.originalFilename").value("data.csv"));
    }

    @Test
    void another_users_file_should_return_403() throws Exception {
        Session owner = registerAndLogin("file-owner@example.com");
        Session intruder = registerAndLogin("file-intruder@example.com");
        UUID fileId = uploadFile(owner, "data.csv");

        mockMvc.perform(authed(get(FILES + "/" + fileId), intruder)).andExpect(status().isForbidden());
    }

    @Test
    void unknown_file_id_should_return_404() throws Exception {
        Session session = registerAndLogin("file-unknown@example.com");

        mockMvc.perform(authed(get(FILES + "/" + UNKNOWN_ID), session)).andExpect(status().isNotFound());
    }

    @Test
    void non_uuid_file_id_should_return_400() throws Exception {
        Session session = registerAndLogin("file-non-uuid@example.com");

        mockMvc.perform(authed(get(FILES + "/not-a-uuid"), session)).andExpect(status().isBadRequest());
    }

    // DOWNLOAD

    @Test
    void owner_download_should_return_200_with_a_url_that_fetches_the_file() throws Exception {
        Session session = registerAndLogin("file-download@example.com");
        UUID fileId = uploadFile(session, "data.csv");

        mockMvc.perform(authed(get(FILES + "/" + fileId + "/download"), session))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.url").isNotEmpty())
            .andExpect(jsonPath("$.data.expiresAt").isNotEmpty());

        HttpResponse<String> response = fetch(downloadUrl(session, fileId));

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo(CSV_BODY);
    }

    @Test
    void file_url_without_a_presigned_signature_should_be_denied() throws Exception {
        Session session = registerAndLogin("file-download-unsigned@example.com");
        UUID fileId = uploadFile(session, "data.csv");
        String url = downloadUrl(session, fileId);

        HttpResponse<String> response = fetch(url.substring(0, url.indexOf('?')));

        assertThat(response.statusCode()).isEqualTo(403);
    }

    @Test
    void file_url_with_a_tampered_signature_should_be_denied() throws Exception {
        Session session = registerAndLogin("file-download-tampered@example.com");
        UUID fileId = uploadFile(session, "data.csv");
        String url = downloadUrl(session, fileId);

        HttpResponse<String> response = fetch(url.replaceAll("X-Amz-Signature=[0-9a-f]+", "X-Amz-Signature=" + "0".repeat(64)));

        assertThat(response.statusCode()).isEqualTo(403);
    }

    @Test
    void another_users_download_should_return_403_without_a_url() throws Exception {
        Session owner = registerAndLogin("file-download-owner@example.com");
        Session intruder = registerAndLogin("file-download-intruder@example.com");
        UUID fileId = uploadFile(owner, "data.csv");

        mockMvc.perform(authed(get(FILES + "/" + fileId + "/download"), intruder))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.data.url").doesNotExist());
    }

    @Test
    void unknown_file_download_should_return_404() throws Exception {
        Session session = registerAndLogin("file-download-unknown@example.com");

        mockMvc.perform(authed(get(FILES + "/" + UNKNOWN_ID + "/download"), session)).andExpect(status().isNotFound());
    }
}
