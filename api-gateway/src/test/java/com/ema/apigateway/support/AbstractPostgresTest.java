package com.ema.apigateway.support;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Base for tests that run against a real Postgres database instead of H2. One container is started per test run,
 * using the same image as docker-compose, and Flyway applies the real migrations to it. Each test runs in a
 * transaction that is rolled back.
 */
@SpringBootTest
@Transactional
@ActiveProfiles({"test", "postgres"})
public abstract class AbstractPostgresTest {
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(DockerImageName.parse("postgres:16"));

    static {
        POSTGRES.start();
    }
}
