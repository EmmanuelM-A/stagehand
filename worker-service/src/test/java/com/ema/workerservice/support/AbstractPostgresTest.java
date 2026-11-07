package com.ema.workerservice.support;

import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Base for every test that touches the database. It starts one Postgres container per test run, using the same
 * image as docker-compose, and points the datasource at it. Flyway then applies the gateway's migrations.
 */
public abstract class AbstractPostgresTest {
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(DockerImageName.parse("postgres:16"));

    static {
        POSTGRES.start();
    }
}
