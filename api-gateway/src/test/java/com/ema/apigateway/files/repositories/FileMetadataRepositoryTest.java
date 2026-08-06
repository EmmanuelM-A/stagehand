package com.ema.apigateway.files.repositories;

import com.ema.apigateway.files.entities.FileMetadata;
import com.ema.apigateway.files.repositories.interfaces.FileMetadataRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Transactional;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest
@Transactional
@TestPropertySource(properties = {
        "spring.flyway.enabled=false",
        "spring.datasource.url=jdbc:h2:mem:testdb;DB_CLOSE_DELAY=-1",
        "spring.datasource.driverClassName=org.h2.Driver",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
class FileMetadataRepositoryTest {

    @Autowired
    private FileMetadataRepository fileMetadataRepository;

    private FileMetadata newFile(UUID userId, String storageKey, String originalFilename, String contentType, Instant uploadedAt) {
        try {
            Constructor<FileMetadata> c = FileMetadata.class.getDeclaredConstructor();
            c.setAccessible(true);
            FileMetadata f = c.newInstance();
            setField(f, "userId", userId);
            setField(f, "storageKey", storageKey);
            setField(f, "originalFilename", originalFilename);
            setField(f, "contentType", contentType);
            setField(f, "uploadedAt", uploadedAt);
            return f;
        } catch (Exception ex) {
            throw new RuntimeException(ex);
        }
    }

    private void setField(Object target, String fieldName, Object value) throws Exception {
        Field fld = target.getClass().getDeclaredField(fieldName);
        fld.setAccessible(true);
        fld.set(target, value);
    }

    @Test
    void create_file_should_persist_and_assign_id() {
        FileMetadata f = newFile(UUID.randomUUID(), "key1", "orig.txt", "text/plain", Instant.now());
        FileMetadata saved = fileMetadataRepository.save(f);
        assertThat(saved.getId()).isNotNull();
        Optional<FileMetadata> found = fileMetadataRepository.findById(saved.getId());
        assertThat(found).isPresent();
        assertThat(found.get().getOriginalFilename()).isEqualTo("orig.txt");
    }

    @Test
    void get_file_by_id_should_return_file() {
        FileMetadata f = newFile(UUID.randomUUID(), "key2", "file.png", "image/png", Instant.now());
        FileMetadata saved = fileMetadataRepository.save(f);
        Optional<FileMetadata> found = fileMetadataRepository.findById(saved.getId());
        assertThat(found).isPresent();
        assertThat(found.get().getStorageKey()).isEqualTo("key2");
    }

    @Test
    void update_file_should_change_original_filename() {
        FileMetadata f = newFile(UUID.randomUUID(), "key3", "old.mp4", "video/mp4", Instant.now());
        FileMetadata saved = fileMetadataRepository.save(f);

        try {
            Field fld = saved.getClass().getDeclaredField("originalFilename");
            fld.setAccessible(true);
            fld.set(saved, "new.mp4");
        } catch (Exception e) {
            throw new RuntimeException(e);
        }

        fileMetadataRepository.saveAndFlush(saved);
        FileMetadata updated = fileMetadataRepository.findById(saved.getId()).orElseThrow();
        assertThat(updated.getOriginalFilename()).isEqualTo("new.mp4");
    }

    @Test
    void delete_file_should_remove() {
        FileMetadata f = newFile(UUID.randomUUID(), "key4", "del.txt", "text/plain", Instant.now());
        FileMetadata saved = fileMetadataRepository.save(f);
        UUID id = saved.getId();

        fileMetadataRepository.deleteById(id);
        assertThat(fileMetadataRepository.findById(id)).isEmpty();
    }

    @Test
    void create_file_with_null_user_id_should_throw_data_integrity_violation() {
        FileMetadata f = newFile(null, "key5", "a.txt", "text/plain", Instant.now());
        assertThrows(DataIntegrityViolationException.class, () -> fileMetadataRepository.saveAndFlush(f));
    }

    @Test
    void find_by_id_should_return_empty_for_non_existing_ids() {
        assertThat(fileMetadataRepository.findById(UUID.randomUUID())).isEmpty();
    }

    @Test
    void create_file_with_null_storage_key_should_throw_data_integrity_violation() {
        FileMetadata f = newFile(UUID.randomUUID(), null, "a.txt", "text/plain", Instant.now());
        assertThrows(DataIntegrityViolationException.class, () -> fileMetadataRepository.saveAndFlush(f));
    }
}
