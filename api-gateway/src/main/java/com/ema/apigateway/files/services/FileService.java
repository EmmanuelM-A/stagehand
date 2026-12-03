package com.ema.apigateway.files.services;

import com.ema.apigateway.auth.entities.User;
import com.ema.apigateway.auth.repositories.UserRepository;
import com.ema.apigateway.config.settings.StorageSettings;
import com.ema.apigateway.exceptions.BadRequestException;
import com.ema.apigateway.exceptions.DatabaseException;
import com.ema.apigateway.exceptions.ForbiddenException;
import com.ema.apigateway.exceptions.InternalServerException;
import com.ema.apigateway.exceptions.NotFoundException;
import com.ema.apigateway.files.dto.DownloadedFile;
import com.ema.apigateway.files.dto.ViewableFile;
import com.ema.apigateway.files.entities.FileMetadata;
import com.ema.apigateway.files.repositories.FileMetadataRepository;
import org.springframework.http.ContentDisposition;
import org.springframework.transaction.annotation.Transactional;
import jakarta.validation.constraints.NotNull;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.multipart.MultipartFile;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.PresignedGetObjectRequest;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
@Validated
public class FileService {
    private static final String CSV_CONTENT_TYPE = "text/csv";
    private static final int MAX_FILENAME_LENGTH = 255;

    private final UserRepository userRepository;
    private final FileMetadataRepository fileMetadataRepository;
    private final S3Client s3Client;
    private final StorageSettings storageSettings;
    private final S3Presigner s3Presigner;

    public FileService(
        UserRepository userRepository,
        FileMetadataRepository fileMetadataRepository,
        S3Client s3Client,
        StorageSettings storageSettings,
        S3Presigner s3Presigner
    ) {
        this.userRepository = userRepository;
        this.fileMetadataRepository = fileMetadataRepository;
        this.s3Client = s3Client;
        this.storageSettings = storageSettings;
        this.s3Presigner = s3Presigner;
    }

    @Transactional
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
        
        filename = filename.substring(Math.max(filename.lastIndexOf('/'), filename.lastIndexOf('\\')) + 1);

        if(filename.length() > MAX_FILENAME_LENGTH) {
            throw new BadRequestException(
                "File name exceeds the maximum allowed length of 255 characters.",
                "FILE_NAME_TOO_LONG"
            );
        }

        if(!filename.toLowerCase(Locale.ROOT).endsWith(".csv")) {
            throw new BadRequestException("An invalid file type was provided", "INVALID_FILE_TYPE");
        }

        verifyUserExists(userId);

        String storageKey = buildStorageKey(userId);

        log.debug(
            "Uploading the file '{}' ({} bytes) for the user '{}' to '{}'",
            filename, file.getSize(), userId, storageKey
        );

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
        } catch (DatabaseException e) {
            log.warn("Saving metadata failed for the object '{}', deleting it from storage", storageKey);
            try {
                s3Client.deleteObject(b -> b.bucket(storageSettings.bucket()).key(storageKey));
            } catch (SdkException cleanupError) {
                e.addSuppressed(cleanupError);
                log.warn("Failed to delete orphaned object {}", storageKey, cleanupError);
            }
            throw e;
        }

        log.info("The file '{}' has been uploaded for the user '{}' as '{}'", filename, userId, saved.getId());

        return ViewableFile.toViewable(saved);
    }

    public Page<ViewableFile> listFilesForUser(
        @NotNull UUID userId,
        @NotNull Pageable pageable
    ) {
        verifyUserExists(userId);

        Page<FileMetadata> files = fileMetadataRepository.listFilesForUser(userId, pageable);

        log.debug(
            "Retrieved {} of {} files for the user '{}'",
            files.getNumberOfElements(), files.getTotalElements(), userId
        );

        return files.map(ViewableFile::toViewable);
    }

    public ViewableFile getFile(@NotNull UUID userId, @NotNull UUID fileId) {
        verifyUserExists(userId);

        FileMetadata fileMetadata = verifyFileExists(fileId);

        verifyFileOwnership(userId, fileMetadata);

        log.debug("Retrieved the file '{}' for the user '{}'", fileId, userId);

        return ViewableFile.toViewable(fileMetadata);
    }

    public DownloadedFile getDownloadUrl(@NotNull UUID userId, @NotNull UUID fileId) {
        verifyUserExists(userId);

        FileMetadata fileMetadata = verifyFileExists(fileId);

        verifyFileOwnership(userId, fileMetadata);

        GetObjectRequest getObjectRequest = GetObjectRequest.builder()
            .bucket(storageSettings.bucket())
            .key(fileMetadata.getStorageKey())
            .responseContentType(fileMetadata.getContentType())
            .responseContentDisposition(
                ContentDisposition.attachment()
                    .filename(fileMetadata.getOriginalFilename(), StandardCharsets.UTF_8)
                    .build().toString()
            )
            .build();

        PresignedGetObjectRequest presigned;

        try {
            presigned = s3Presigner.presignGetObject(
                GetObjectPresignRequest.builder()
                    .signatureDuration(Duration.ofMinutes(storageSettings.downloadUrlExpiryMins()))
                    .getObjectRequest(getObjectRequest)
                    .build()
            );
        } catch (SdkException e) {
            throw new InternalServerException(
                "An error occurred while generating the download URL.",
                "FILE_DOWNLOAD_URL_FAILED",
                e
            );
        }

        log.debug(
            "Generated a download URL for the file '{}' for the user '{}', expiring at {}",
            fileId, userId, presigned.expiration()
        );

        return new DownloadedFile(presigned.url().toString(), presigned.expiration());
    }

    private void verifyUserExists(UUID userId) {
        Optional<User> user = userRepository.findUserById(userId);

        if(user.isEmpty()) {
            throw new NotFoundException(
                "The user with the provided ID does not exist.",
                "USER_NOT_FOUND"
            );
        }
    }

    private FileMetadata verifyFileExists(UUID fileId) {
        Optional<FileMetadata> fileMetadata = fileMetadataRepository.findFileById(fileId);

        if(fileMetadata.isEmpty()) {
            throw new NotFoundException("The file with the provided ID does not exist.", "FILE_NOT_FOUND");
        }

        return fileMetadata.get();
    }

    private void verifyFileOwnership(UUID userId, FileMetadata fileMetadata) {
        if(!fileMetadata.getUserId().equals(userId)) {
            log.warn(
                "The user '{}' attempted to access the file '{}' owned by another user",
                userId, fileMetadata.getId()
            );
            throw new ForbiddenException(
                "The user does not have permission to access the requested file.",
                "FILE_ACCESS_DENIED"
            );
        }
    }

    private String buildStorageKey(UUID userId) {
        return "uploads/" + userId + "/" + UUID.randomUUID() + ".csv";
    }
}
