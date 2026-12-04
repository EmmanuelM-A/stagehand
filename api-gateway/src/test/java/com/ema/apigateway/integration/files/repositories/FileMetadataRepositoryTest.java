package com.ema.apigateway.integration.files.repositories;

import com.ema.apigateway.files.entities.FileMetadata;
import com.ema.apigateway.files.repositories.FileMetadataRepository;
import com.ema.apigateway.support.AbstractPostgresTest;
import com.ema.apigateway.support.TestUsers;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@Transactional
@Tag("integration:db-repo")
class FileMetadataRepositoryTest extends AbstractPostgresTest {

    @Autowired
    private FileMetadataRepository fileMetadataRepository;

    @PersistenceContext
    private EntityManager entityManager;

    // ////////////////////////////////////// HELPER METHODS //////////////////////////////////////

    private FileMetadata persistFile(UUID userId, String originalFilename, Instant uploadedAt) {
        FileMetadata file = new FileMetadata(
            userId, "uploads/" + userId + "/" + UUID.randomUUID() + ".csv", originalFilename, "text/csv"
        );
        ReflectionTestUtils.setField(file, "uploadedAt", uploadedAt);
        entityManager.persist(file);
        entityManager.flush();
        return file;
    }

    // ////////////////////////////////////////// create //////////////////////////////////////////

    @Test
    void create_should_persist_and_assign_id() {
        UUID userId = TestUsers.persistUser(entityManager);
        FileMetadata file = new FileMetadata(userId, "uploads/key.csv", "data.csv", "text/csv");

        FileMetadata result = fileMetadataRepository.create(file);

        assertThat(result.getId()).isNotNull();
        assertThat(result.getUserId()).isEqualTo(userId);
        assertThat(result.getStorageKey()).isEqualTo("uploads/key.csv");
        assertThat(result.getUploadedAt()).isNotNull();
    }

    // ////////////////////////////////////// findFileById //////////////////////////////////////

    @Test
    void find_file_by_id_should_return_file() {
        FileMetadata file = persistFile(TestUsers.persistUser(entityManager), "data.csv", Instant.now());
        entityManager.clear();

        Optional<FileMetadata> found = fileMetadataRepository.findFileById(file.getId());

        assertThat(found).isPresent();
        assertThat(found.get().getOriginalFilename()).isEqualTo("data.csv");
        assertThat(found.get().getStorageKey()).isEqualTo(file.getStorageKey());
    }

    @Test
    void find_file_by_id_should_return_empty_for_non_existing_id() {
        assertThat(fileMetadataRepository.findFileById(UUID.randomUUID())).isEmpty();
    }

    // //////////////////////////////////// listFilesForUser ////////////////////////////////////

    @Test
    void list_files_for_user_should_return_only_that_users_files_newest_first() {
        UUID userA = TestUsers.persistUser(entityManager);
        UUID userB = TestUsers.persistUser(entityManager);
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);

        persistFile(userA, "oldest.csv", now.minus(2, ChronoUnit.HOURS));
        persistFile(userA, "newest.csv", now);
        persistFile(userA, "middle.csv", now.minus(1, ChronoUnit.HOURS));
        persistFile(userB, "other.csv", now);
        entityManager.clear();

        Page<FileMetadata> page = fileMetadataRepository.listFilesForUser(userA, PageRequest.of(0, 10));

        assertThat(page.getTotalElements()).isEqualTo(3);
        assertThat(page.getContent())
            .extracting(FileMetadata::getOriginalFilename)
            .containsExactly("newest.csv", "middle.csv", "oldest.csv");
    }

    @Test
    void list_files_for_user_should_return_the_requested_page() {
        UUID userId = TestUsers.persistUser(entityManager);
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);

        for (int i = 0; i < 3; i++) {
            persistFile(userId, "file-" + i + ".csv", now.minus(i, ChronoUnit.MINUTES));
        }
        entityManager.clear();

        Page<FileMetadata> page = fileMetadataRepository.listFilesForUser(userId, PageRequest.of(1, 2));

        assertThat(page.getTotalElements()).isEqualTo(3);
        assertThat(page.getContent())
            .extracting(FileMetadata::getOriginalFilename)
            .containsExactly("file-2.csv");
    }
}
