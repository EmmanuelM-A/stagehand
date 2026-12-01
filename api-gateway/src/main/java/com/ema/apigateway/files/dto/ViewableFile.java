package com.ema.apigateway.files.dto;

import com.ema.apigateway.files.entities.FileMetadata;

import java.time.Instant;
import java.util.UUID;

public record ViewableFile(
    UUID id,
    UUID userId,
    String originalFilename,
    String contentType,
    Instant uploadedAt
) {
    public static ViewableFile toViewable(FileMetadata entity) {
        return new ViewableFile(
            entity.getId(),
            entity.getUserId(),
            entity.getOriginalFilename(),
            entity.getContentType(),
            entity.getUploadedAt()
        );
    }
}
