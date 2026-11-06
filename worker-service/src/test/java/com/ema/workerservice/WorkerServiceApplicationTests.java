package com.ema.workerservice;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest
@ActiveProfiles("test")
class WorkerServiceApplicationTests {
  // Redis auto-configuration is excluded in the test profile, so the lock service needs a mock template.
  @MockitoBean
  private StringRedisTemplate redisTemplate;

  @Test
  void contextLoads() {}
}
