package com.ema.workerservice.support;

import com.ema.workerservice.execution.repositories.JobExecutionRepository;
import com.ema.workerservice.execution.services.JobExecutionService;
import com.ema.workerservice.steps.handlers.TransformStepHandler;
import com.ema.workerservice.steps.notify.Notifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.rabbitmq.RabbitMQContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Base for tests against real RabbitMQ and Redis containers, started once per run and shared by every
 * subclass. The spies are declared here so all subclasses share one Spring context, since a second context
 * would attach a second set of listeners to the same queue.
 */
@SpringBootTest
@ActiveProfiles("integration")
public abstract class AbstractIntegrationTest extends AbstractPostgresTest {
    @ServiceConnection
    static final RabbitMQContainer RABBIT = new RabbitMQContainer(DockerImageName.parse("rabbitmq:3-management"));

    @ServiceConnection(name = "redis")
    static final GenericContainer<?> REDIS = new GenericContainer<>(DockerImageName.parse("redis:7"))
        .withExposedPorts(6379);

    static {
        RABBIT.start();
        REDIS.start();
    }

    @MockitoSpyBean
    protected JobExecutionRepository jobExecutionRepository;

    @MockitoSpyBean
    protected JobExecutionService jobExecutionService;

    @MockitoSpyBean
    protected TransformStepHandler transformStepHandler;

    @MockitoSpyBean
    protected Notifier notifier;
}
