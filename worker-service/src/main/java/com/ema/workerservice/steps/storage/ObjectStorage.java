package com.ema.workerservice.steps.storage;

import com.ema.workerservice.config.settings.StorageSettings;
import com.ema.workerservice.exceptions.StepFailedException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;

/**
 * Reads and writes the CSV objects that steps pass between each other. A missing object fails the step
 * permanently; any other storage error is left to propagate so the job is retried.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ObjectStorage {
    private static final String CSV_CONTENT_TYPE = "text/csv";

    private final S3Client s3Client;
    private final StorageSettings storageSettings;

    /**
     * Opens the object for reading. The caller must close the returned reader, which also closes the
     * underlying connection.
     */
    public Reader read(String key) {
        try {
            return new InputStreamReader(
                s3Client.getObject(builder -> builder.bucket(storageSettings.bucket()).key(key)),
                StandardCharsets.UTF_8
            );
        } catch (NoSuchKeyException e) {
            throw new StepFailedException(
                "The input file for this step could not be found in storage",
                "STEP_INPUT_NOT_FOUND"
            );
        }
    }

    public void write(String key, String content) {
        log.debug("Writing {} characters to '{}'", content.length(), key);

        s3Client.putObject(
            builder -> builder.bucket(storageSettings.bucket()).key(key).contentType(CSV_CONTENT_TYPE),
            RequestBody.fromString(content, StandardCharsets.UTF_8)
        );
    }
}
