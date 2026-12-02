package com.ema.apigateway.files.controllers;

import com.ema.apigateway.auth.domain.AuthenticatedUser;
import com.ema.apigateway.files.dto.DownloadedFile;
import com.ema.apigateway.files.dto.ViewableFile;
import com.ema.apigateway.files.services.FileService;
import com.ema.apigateway.responses.ApiResponse;
import com.ema.apigateway.responses.SuccessResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import lombok.extern.slf4j.Slf4j;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/files")
@Slf4j
public class FileController {
    private final FileService fileService;

    public FileController(FileService fileService) {
        this.fileService = fileService;
    }

    @PostMapping(value = "", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<SuccessResponse<ViewableFile>> uploadFile(
        @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
        @RequestParam("file") MultipartFile file
    ) {
        log.debug("File upload requested by the user '{}'", authenticatedUser.userId());

        ViewableFile uploadedFile = fileService.uploadFile(
            authenticatedUser.userId(),
            file
        );

        return ApiResponse.success(
            HttpStatus.CREATED,
            "File uploaded successfully.",
            uploadedFile
        );
    }

    @GetMapping("")
    public ResponseEntity<SuccessResponse<Page<ViewableFile>>> listFiles(
        @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
        @PageableDefault(size = 10) Pageable paginate
    ) {
        log.debug("File list requested by the user '{}' for page {}", authenticatedUser.userId(), paginate.getPageNumber());

        Page<ViewableFile> files = fileService.listFilesForUser(
            authenticatedUser.userId(),
            paginate
        );

        return ApiResponse.success(
            HttpStatus.OK,
            "Files retrieved successfully.",
            files
        );
    }

    @GetMapping("/{fileId}")
    public ResponseEntity<SuccessResponse<ViewableFile>> getFile(
        @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
        @PathVariable UUID fileId
    ) {
        log.debug("File '{}' requested by the user '{}'", fileId, authenticatedUser.userId());

        ViewableFile file = fileService.getFile(
            authenticatedUser.userId(),
            fileId
        );

        return ApiResponse.success(
            HttpStatus.OK,
            "File retrieved successfully.",
            file
        );
    }

    @GetMapping("/{fileId}/download")
    public ResponseEntity<SuccessResponse<DownloadedFile>> downloadFile(
        @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
        @PathVariable UUID fileId
    ) {
        log.debug("Download URL for the file '{}' requested by the user '{}'", fileId, authenticatedUser.userId());

        DownloadedFile downloadedFile = fileService.getDownloadUrl(
            authenticatedUser.userId(),
            fileId
        );

        return ApiResponse.success(
            HttpStatus.OK,
            "Presigned download URL generated successfully.",
            downloadedFile
        );
    }
}
