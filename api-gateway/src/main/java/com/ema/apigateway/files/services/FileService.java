package com.ema.apigateway.files.services;

import com.ema.apigateway.auth.entities.User;
import com.ema.apigateway.auth.repositories.UserRepository;
import com.ema.apigateway.config.settings.StorageSettings;
import com.ema.apigateway.exceptions.BadRequestException;
import com.ema.apigateway.exceptions.InternalServerException;
import com.ema.apigateway.exceptions.NotFoundException;
import com.ema.apigateway.files.dto.ViewableFile;
import com.ema.apigateway.files.entities.FileMetadata;
import com.ema.apigateway.files.repositories.FileMetadataRepository;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.multipart.MultipartFile;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

import java.io.IOException;
import java.nio.file.Paths;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
@Validated
public class FileService {
    private final UserRepository userRepository;
    private final FileMetadataRepository fileMetadataRepository;
    private final S3Client s3Client;
    private final StorageSettings storageSettings;

    public FileService(
        UserRepository userRepository,
        FileMetadataRepository fileMetadataRepository,
        S3Client s3Client,
        StorageSettings storageSettings
    ) {
        this.userRepository = userRepository;
        this.fileMetadataRepository = fileMetadataRepository;
        this.s3Client = s3Client;
        this.storageSettings = storageSettings;
    }

    public ViewableFile uploadFile(
        @NotNull UUID userId,
        MultipartFile file
    ) {
        if(file == null || file.isEmpty()) {
            throw new BadRequestException("No file provided for upload.", "FILE_REQUIRED");
        }

        String filename = file.getOriginalFilename();

        if(filename == null || filename.isBlank()) {
            throw new BadRequestException("File name is missing or empty.", "NO_FILE_NAME");
        }

        if(!filename.endsWith(".csv") || !filename.endsWith(".CSV")) {
            throw new BadRequestException("Only CSV files are allowed.", "INVALID_FILE_TYPE");
        }

        filename = Paths.get(filename).getFileName().toString();

        verifyUserExists(userId);

        String storageKey = buildStorageKey(userId);

        String CSV_CONTENT_TYPE = "text/csv";

        try {
            s3Client.putObject(
                PutObjectRequest.builder()
                    .bucket(storageSettings.bucket())
                    .key(storageKey)
                    .contentType(CSV_CONTENT_TYPE)
                    .build(),
                RequestBody.fromInputStream(file.getInputStream(), file.getSize())
            );
        } catch(IOException | SdkException e) {
            throw new InternalServerException(
                "An error occurred while uploading the file to storage.",
                "FILE_UPLOAD_FAILED",
                e
            );
        }

        FileMetadata entity = new FileMetadata(userId, storageKey, filename, CSV_CONTENT_TYPE);

        FileMetadata saved;

        try {
            saved = fileMetadataRepository.create(entity);
        } catch (RuntimeException e) {
            s3Client.deleteObject(
                builder ->  builder
                    .bucket(storageSettings.bucket())
                    .key(storageKey)
            );
            throw e;
        }

        return ViewableFile.toViewable(saved);
    }

    private void verifyUserExists(UUID userId) {
        Optional<User> user = userRepository.findUserById(userId);

        if(user.isEmpty()) throw new NotFoundException("The user with the provided ID does not exist.", "USER_NOT_FOUND");
    }

    private FileMetadata verifyFileExists(UUID fileId) {
        Optional<FileMetadata> fileMetadata = fileMetadataRepository.findFileById(fileId);

        if(fileMetadata.isEmpty()) {
            throw new NotFoundException("The file with the provided ID does not exist.", "FILE_NOT_FOUND");
        }

        return fileMetadata.get();
    }

    private String buildStorageKey(UUID userId) {
        return "uploads/" + userId + "/" + UUID.randomUUID() + ".csv";
    }
}
