package com.ema.apigateway.support;

import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MinIOContainer;
import org.testcontainers.utility.DockerImageName;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;

import java.net.URI;

/**
 * Base for tests that touch file storage. Starts one MinIO container per test run next to Postgres, creates the
 * bucket, and points the app's S3 client at it with the container's credentials.
 */
public abstract class AbstractStorageTest extends AbstractPostgresTest {
    protected static final String BUCKET = "stagehand-files-test";

    static final MinIOContainer MINIO = new MinIOContainer(
        DockerImageName.parse("bitnamilegacy/minio:2025.7.23-debian-12-r5").asCompatibleSubstituteFor("minio/minio"))
        .withCommand("server", "--console-address", ":9001", "/bitnami/minio/data");

    static {
        MINIO.start();

        try (S3Client admin = S3Client.builder()
            .endpointOverride(URI.create(MINIO.getS3URL()))
            .region(Region.US_EAST_1)
            .credentialsProvider(StaticCredentialsProvider.create(
                AwsBasicCredentials.create(MINIO.getUserName(), MINIO.getPassword())))
            .forcePathStyle(true)
            .build()) {
            admin.createBucket(b -> b.bucket(BUCKET));
        }
    }

    @DynamicPropertySource
    static void storageProperties(DynamicPropertyRegistry registry) {
        registry.add("app.storage.endpoint", MINIO::getS3URL);
        registry.add("app.storage.bucket", () -> BUCKET);
        registry.add("app.storage.access-key", MINIO::getUserName);
        registry.add("app.storage.secret-key", MINIO::getPassword);
    }
}
