package com.ema.workerservice.files.repositories.custom;

import com.ema.workerservice.exceptions.DatabaseException;
import com.ema.workerservice.files.entities.FileMetadata;
import com.ema.workerservice.files.repositories.interfaces.FileMetadataRepositoryCustom;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public class FileMetadataRepositoryImpl implements FileMetadataRepositoryCustom {
    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public Optional<FileMetadata> findFileById(UUID fileId) {
        try {
            FileMetadata fileMetadata = entityManager.find(FileMetadata.class, fileId);
            if (fileMetadata != null) {
                entityManager.detach(fileMetadata);
            }
            return Optional.ofNullable(fileMetadata);
        } catch (Exception e) {
            throw new DatabaseException(
                "An error occurred whilst retrieving a file by ID",
                "ERROR_FETCHING_FILE",
                e
            );
        }
    }

    @Override
    public UUID upsertFile(UUID userId, String storageKey, String originalFileName, String contentType) {
        try {
            Object id = entityManager.createNativeQuery(
                "INSERT INTO file_metadata (user_id, storage_key, original_filename, content_type) " +
                    "VALUES (:userId, :storageKey, :originalFileName, :contentType) " +
                    "ON CONFLICT (storage_key) DO UPDATE SET uploaded_at = now() " +
                    "RETURNING id")
                .setParameter("userId", userId)
                .setParameter("storageKey", storageKey)
                .setParameter("originalFileName", originalFileName)
                .setParameter("contentType", contentType)
                .getSingleResult();

            return UUID.fromString(id.toString());
        } catch (Exception e) {
            throw new DatabaseException(
                "An error occurred whilst upserting a file",
                "ERROR_UPSERTING_FILE",
                e
            );
        }
    }
}
