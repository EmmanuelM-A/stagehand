package com.ema.apigateway.integration.files.services;

import com.ema.apigateway.config.settings.StorageSettings;
import com.ema.apigateway.exceptions.BadRequestException;
import com.ema.apigateway.exceptions.DatabaseException;
import com.ema.apigateway.exceptions.ForbiddenException;
import com.ema.apigateway.exceptions.NotFoundException;
import com.ema.apigateway.files.dto.DownloadedFile;
import com.ema.apigateway.files.dto.ViewableFile;
import com.ema.apigateway.files.entities.FileMetadata;
import com.ema.apigateway.files.repositories.FileMetadataRepository;
import com.ema.apigateway.files.services.FileService;
import com.ema.apigateway.support.AbstractStorageTest;
import com.ema.apigateway.support.TestUsers;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.annotation.Transactional;
import software.amazon.awssdk.services.s3.S3Client;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;

@Transactional
@Tag("integration:service")
class FileServiceTest extends AbstractStorageTest {

    private static final String CSV_BODY = "date,amount\n2026-01-01,10\n";
    private static final HttpClient HTTP_CLIENT = HttpClient.newHttpClient();

    @Autowired
    private FileService fileService;

    @Autowired
    private S3Client s3Client;

    @Autowired
    private StorageSettings storageSettings;

    @MockitoSpyBean
    private FileMetadataRepository fileMetadataRepository;

    @PersistenceContext
    private EntityManager entityManager;

    // ////////////////////////////////////// HELPER METHODS //////////////////////////////////////

    private static MockMultipartFile csv(String filename) {
        return new MockMultipartFile("file", filename, "text/csv", CSV_BODY.getBytes(StandardCharsets.UTF_8));
    }

    private ViewableFile upload(UUID userId, String filename) {
        return fileService.uploadFile(userId, csv(filename));
    }

    private int objectCountForUser(UUID userId) {
        return s3Client.listObjectsV2(b -> b.bucket(BUCKET).prefix("uploads/" + userId + "/")).keyCount();
    }

    private long rowCountForUser(UUID userId) {
        return entityManager.createQuery(
                "SELECT COUNT(file) FROM FileMetadata file WHERE file.userId = :userId", Long.class
            )
            .setParameter("userId", userId)
            .getSingleResult();
    }

    private static HttpResponse<String> fetch(String url) throws Exception {
        return HTTP_CLIENT.send(HttpRequest.newBuilder(URI.create(url)).GET().build(), HttpResponse.BodyHandlers.ofString());
    }

    private static Stream<Arguments> invalidUploads() {
        return Stream.of(
            arguments("empty-file", new MockMultipartFile("file", "data.csv", "text/csv", new byte[0])),
            arguments("blank-filename", csv("  ")),
            arguments("not-a-csv", csv("data.txt")),
            arguments("filename-too-long", csv("a".repeat(252) + ".csv"))
        );
    }

    // //////////////////////////////////////// uploadFile ////////////////////////////////////////

    @Test
    void upload_file_should_store_object_and_save_metadata() {
        UUID userId = TestUsers.persistUser(entityManager);

        ViewableFile result = upload(userId, "data.csv");

        FileMetadata saved = entityManager.find(FileMetadata.class, result.id());
        assertThat(saved).isNotNull();
        assertThat(saved.getUserId()).isEqualTo(userId);
        assertThat(saved.getOriginalFilename()).isEqualTo("data.csv");

        String stored = s3Client.getObjectAsBytes(b -> b.bucket(BUCKET).key(saved.getStorageKey()))
            .asString(StandardCharsets.UTF_8);
        assertThat(stored).isEqualTo(CSV_BODY);
    }

    @Test
    void upload_file_should_accept_uppercase_extension_and_strip_client_path() {
        UUID userId = TestUsers.persistUser(entityManager);

        ViewableFile result = upload(userId, "C:\\Users\\someone\\DATA.CSV");

        assertThat(result.originalFilename()).isEqualTo("DATA.CSV");
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidUploads")
    void upload_file_should_reject_invalid_files_and_store_nothing(String name, MockMultipartFile file) {
        UUID userId = TestUsers.persistUser(entityManager);

        assertThrows(BadRequestException.class, () -> fileService.uploadFile(userId, file));

        assertThat(rowCountForUser(userId)).isZero();
        assertThat(objectCountForUser(userId)).isZero();
    }

    @Test
    void upload_file_should_store_nothing_for_unknown_user() {
        UUID unknownUser = UUID.randomUUID();

        assertThrows(NotFoundException.class, () -> upload(unknownUser, "data.csv"));

        assertThat(objectCountForUser(unknownUser)).isZero();
    }

    @Test
    void upload_file_should_delete_stored_object_when_saving_metadata_fails() {
        UUID userId = TestUsers.persistUser(entityManager);
        doThrow(new DatabaseException("forced", "FORCED"))
            .when(fileMetadataRepository).create(any());

        assertThrows(DatabaseException.class, () -> upload(userId, "data.csv"));

        assertThat(objectCountForUser(userId)).isZero();
        assertThat(rowCountForUser(userId)).isZero();
    }

    // ///////////////////////////////////// listFilesForUser /////////////////////////////////////

    @Test
    void list_files_for_user_should_return_only_that_users_files() {
        UUID userA = TestUsers.persistUser(entityManager);
        UUID userB = TestUsers.persistUser(entityManager);
        upload(userA, "a1.csv");
        upload(userA, "a2.csv");
        upload(userB, "b1.csv");

        Page<ViewableFile> page = fileService.listFilesForUser(userA, PageRequest.of(0, 10));

        assertThat(page.getTotalElements()).isEqualTo(2);
        assertThat(page.getContent()).allMatch(file -> file.userId().equals(userA));
    }

    // ////////////////////////////////////////// getFile //////////////////////////////////////////

    @Test
    void get_file_should_return_the_owners_file() {
        UUID userId = TestUsers.persistUser(entityManager);
        ViewableFile uploaded = upload(userId, "data.csv");

        ViewableFile found = fileService.getFile(userId, uploaded.id());

        assertThat(found.id()).isEqualTo(uploaded.id());
        assertThat(found.originalFilename()).isEqualTo("data.csv");
    }

    @Test
    void get_file_should_reject_another_users_file() {
        UUID owner = TestUsers.persistUser(entityManager);
        UUID other = TestUsers.persistUser(entityManager);
        ViewableFile uploaded = upload(owner, "data.csv");

        assertThrows(ForbiddenException.class, () -> fileService.getFile(other, uploaded.id()));
    }

    @Test
    void get_file_should_throw_not_found_for_unknown_file() {
        UUID userId = TestUsers.persistUser(entityManager);

        assertThrows(NotFoundException.class, () -> fileService.getFile(userId, UUID.randomUUID()));
    }

    // ////////////////////////////////////// getDownloadUrl //////////////////////////////////////

    @Test
    void get_download_url_should_return_a_url_that_downloads_the_file_under_its_original_name() throws Exception {
        UUID userId = TestUsers.persistUser(entityManager);
        ViewableFile uploaded = upload(userId, "report.csv");

        DownloadedFile download = fileService.getDownloadUrl(userId, uploaded.id());

        assertThat(download.expiresAt()).isBetween(Instant.now(), Instant.now().plus(Duration.ofMinutes(storageSettings.downloadUrlExpiryMins() + 1)));

        HttpResponse<String> response = fetch(download.url());
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo(CSV_BODY);
        assertThat(response.headers().firstValue("Content-Disposition")).hasValueSatisfying(
            header -> assertThat(header).contains("attachment").contains("report.csv")
        );
    }

    @Test
    void get_download_url_should_reject_another_users_file() {
        UUID owner = TestUsers.persistUser(entityManager);
        UUID other = TestUsers.persistUser(entityManager);
        ViewableFile uploaded = upload(owner, "data.csv");

        assertThrows(ForbiddenException.class, () -> fileService.getDownloadUrl(other, uploaded.id()));
    }

    @Test
    void get_download_url_should_throw_not_found_for_unknown_file() {
        UUID userId = TestUsers.persistUser(entityManager);

        assertThrows(NotFoundException.class, () -> fileService.getDownloadUrl(userId, UUID.randomUUID()));
    }
}
