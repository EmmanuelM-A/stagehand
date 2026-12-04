package com.ema.workerservice.support;

import com.ema.workerservice.execution.repositories.JobExecutionRepository;
import com.ema.workerservice.execution.services.JobExecutionService;
import com.ema.workerservice.steps.handlers.TransformStepHandler;
import com.ema.workerservice.steps.handlers.ValidateStepHandler;
import com.ema.workerservice.steps.notify.Notifier;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.MinIOContainer;
import org.testcontainers.rabbitmq.RabbitMQContainer;
import org.testcontainers.utility.DockerImageName;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;

import java.net.URI;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;

/**
 * Base for tests against real RabbitMQ, Redis and MinIO containers, started once per run and shared by every
 * subclass. The app reads MinIO credentials through the SDK's default chain, so they are passed as the
 * {@code aws.accessKeyId} / {@code aws.secretAccessKey} system properties. The spies are declared here so all subclasses share one Spring context, since a second context
 * would attach a second set of listeners to the same queue.
 */
@SpringBootTest
@ActiveProfiles("integration")
public abstract class AbstractIntegrationTest extends AbstractPostgresTest {
    protected static final String BUCKET = "stagehand-files-test";

    @ServiceConnection
    static final RabbitMQContainer RABBIT = new RabbitMQContainer(DockerImageName.parse("rabbitmq:3-management"));

    @ServiceConnection(name = "redis")
    static final GenericContainer<?> REDIS = new GenericContainer<>(DockerImageName.parse("redis:7"))
        .withExposedPorts(6379);

    static final MinIOContainer MINIO = new MinIOContainer(
        DockerImageName.parse("bitnamilegacy/minio:2025.7.23-debian-12-r5").asCompatibleSubstituteFor("minio/minio"))
        .withCommand("server", "--console-address", ":9001", "/bitnami/minio/data");

    static {
        RABBIT.start();
        REDIS.start();
        MINIO.start();

        System.setProperty("aws.accessKeyId", MINIO.getUserName());
        System.setProperty("aws.secretAccessKey", MINIO.getPassword());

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
    }

    @MockitoSpyBean
    protected JobExecutionRepository jobExecutionRepository;

    @MockitoSpyBean
    protected JobExecutionService jobExecutionService;

    @MockitoSpyBean
    protected ValidateStepHandler validateStepHandler;

    @MockitoSpyBean
    protected TransformStepHandler transformStepHandler;

    @MockitoSpyBean
    protected Notifier notifier;

    // The real EmailNotifier would try to reach an SMTP server that isn't running in tests.
    @BeforeEach
    void stubNotifier() {
        doNothing().when(notifier).send(any());
        doNothing().when(notifier).sendRunFailed(any());
    }
}
