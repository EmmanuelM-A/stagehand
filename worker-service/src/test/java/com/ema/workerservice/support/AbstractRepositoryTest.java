package com.ema.workerservice.support;

import com.ema.workerservice.config.settings.StorageSettings;
import com.ema.workerservice.execution.repositories.JobExecutionRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import software.amazon.awssdk.services.s3.S3Client;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

/**
 * Base for repository tests against Postgres. Each test runs in a transaction that is rolled back, and the
 * RabbitMQ and Redis templates are mocked because the test profile excludes their auto-configuration.
 */
@SpringBootTest
@Transactional
@ActiveProfiles("test")
public abstract class AbstractRepositoryTest extends AbstractPostgresTest {
    @MockitoBean
    private StringRedisTemplate redisTemplate;

    @MockitoBean
    private RabbitTemplate rabbitTemplate;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private S3Client s3Client;

    @Autowired
    private StorageSettings storageSettings;

    @Autowired
    protected JobExecutionRepository jobExecutionRepository;

    @PersistenceContext
    protected EntityManager entityManager;

    protected ExecutionFixtures fixtures;

    @BeforeEach
    void setUpFixtures() {
        fixtures = new ExecutionFixtures(jdbcTemplate, jobExecutionRepository, s3Client, storageSettings);
    }
}
