package com.ema.apigateway.files.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Getter
@Table(name = "file_metadata")
public class FileMetadata {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false)
    @Setter
    private UUID userId;

    @Column(name = "storage_key", nullable = false, length = 500)
    @Setter
    private String storageKey;

    @Column(name = "original_filename", nullable = false, length = 255)
    @Setter
    private String originalFilename;

    @Column(name = "content_type", length = 100)
    @Setter
    private String contentType;

    @Column(name = "uploaded_at", nullable = false)
    private Instant uploadedAt;

    protected FileMetadata() {}
}
