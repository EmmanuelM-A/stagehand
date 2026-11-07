package com.ema.apigateway.support;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Base for every Spring test. One Postgres container is started per test run, using the same image as
 * docker-compose, and Flyway applies the real migrations to it. Subclasses add {@code @Transactional} when they
 * want each test rolled back.
 */
@SpringBootTest
@ActiveProfiles("test")
public abstract class AbstractPostgresTest {
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(DockerImageName.parse("postgres:16"));

    static {
        POSTGRES.start();
    }
}
