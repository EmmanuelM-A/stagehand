package com.ema.workerservice.files.repositories;

import com.ema.workerservice.files.entities.FileMetadata;
import com.ema.workerservice.files.repositories.interfaces.FileMetadataRepositoryCustom;
import org.springframework.data.repository.Repository;

import java.util.UUID;

public interface FileMetadataRepository extends Repository<FileMetadata, UUID>, FileMetadataRepositoryCustom {}
