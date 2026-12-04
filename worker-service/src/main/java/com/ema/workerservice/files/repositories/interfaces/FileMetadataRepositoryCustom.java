package com.ema.workerservice.files.repositories.interfaces;

import com.ema.workerservice.files.entities.FileMetadata;

import java.util.Optional;
import java.util.UUID;

public interface FileMetadataRepositoryCustom {
    Optional<FileMetadata> findFileById(UUID fileId);

    UUID upsertFile(UUID userId, String storageKey, String originalFileName, String contentType);
}
