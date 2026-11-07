package com.ema.workerservice.integration;

import com.ema.workerservice.support.AbstractPostgresTest;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest
@ActiveProfiles("test")
class WorkerServiceApplicationTests extends AbstractPostgresTest {
  // Redis and RabbitMQ auto-configuration are excluded in the test profile, so their templates are mocked.
  @MockitoBean
  private StringRedisTemplate redisTemplate;

  @MockitoBean
  private RabbitTemplate rabbitTemplate;

  @Test
  void contextLoads() {}
}
