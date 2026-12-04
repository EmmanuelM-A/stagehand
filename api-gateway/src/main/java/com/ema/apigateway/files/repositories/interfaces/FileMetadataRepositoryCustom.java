package com.ema.apigateway.files.repositories.interfaces;

import com.ema.apigateway.exceptions.DatabaseException;
import com.ema.apigateway.files.entities.FileMetadata;
import jakarta.validation.constraints.NotNull;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.Optional;
import java.util.UUID;

/**
 * Custom repository interface for FileMetadata entity.
 */
public interface FileMetadataRepositoryCustom {
    /**
     * Creates a new file metadata record in the database.
     * @param fileMetadata The file metadata entity to be created.
     * @return The created file metadata entity.
     * @throws DatabaseException If there is an error during the database operation.
     */
    FileMetadata create(@NotNull FileMetadata fileMetadata);

    /**
     * Finds a file's metadata by its ID.
     * @param fileId The UUID of the file to be retrieved.
     * @return The file metadata entity if found, or empty if not found.
     * @throws DatabaseException If there is an error during the database operation.
     */
    Optional<FileMetadata> findFileById(@NotNull UUID fileId);

    /**
     * Lists the files uploaded by a specific user, newest first, with pagination support.
     * @param userId The UUID of the user whose files are to be listed.
     * @param pageable The pagination information.
     * @return A page of file metadata belonging to the specified user.
     * @throws DatabaseException If there is an error during the database operation.
     */
    Page<FileMetadata> listFilesForUser(@NotNull UUID userId, @NotNull Pageable pageable);
}
