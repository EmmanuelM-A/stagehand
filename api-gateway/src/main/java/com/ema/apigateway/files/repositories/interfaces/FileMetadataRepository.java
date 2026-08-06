package com.ema.apigateway.files.repositories.interfaces;

import com.ema.apigateway.files.entities.FileMetadata;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface FileMetadataRepository extends JpaRepository<FileMetadata, UUID> {
}
