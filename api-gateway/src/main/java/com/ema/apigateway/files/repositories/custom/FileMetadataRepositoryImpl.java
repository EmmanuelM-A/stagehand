package com.ema.apigateway.files.repositories.custom;

import com.ema.apigateway.exceptions.DatabaseException;
import com.ema.apigateway.files.entities.FileMetadata;
import com.ema.apigateway.files.repositories.interfaces.FileMetadataRepositoryCustom;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
@Validated
public class FileMetadataRepositoryImpl implements FileMetadataRepositoryCustom {
    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public FileMetadata create(FileMetadata fileMetadata) {
        try {
            entityManager.persist(fileMetadata);
            entityManager.flush();
            return fileMetadata;
        } catch (Exception e) {
            throw new DatabaseException(
                "An error occurred whilst creating file metadata",
                "FILE_METADATA_CREATION_ERROR",
                e
            );
        }
    }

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
    public Page<FileMetadata> listFilesForUser(UUID userId, Pageable pageable) {
        try {
            List<FileMetadata> files = entityManager.createQuery(
                    "SELECT file FROM FileMetadata file " +
                        "WHERE file.userId = :userId " +
                        "ORDER BY file.uploadedAt DESC, file.id", FileMetadata.class
                )
                .setParameter("userId", userId)
                .setFirstResult((int) pageable.getOffset())
                .setMaxResults(pageable.getPageSize())
                .getResultList();

            Long total = entityManager.createQuery(
                    "SELECT COUNT(file) FROM FileMetadata file " +
                        "WHERE file.userId = :userId", Long.class
                )
                .setParameter("userId", userId)
                .getSingleResult();

            return new PageImpl<>(files, pageable, total);
        } catch (Exception e) {
            throw new DatabaseException(
                "An error occurred whilst listing files for a user",
                "ERROR_FETCHING_FILES",
                e
            );
        }
    }
}
