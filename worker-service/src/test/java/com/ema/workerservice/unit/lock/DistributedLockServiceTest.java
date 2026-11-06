package com.ema.workerservice.unit.lock;

import com.ema.workerservice.lock.DistributedLockService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.RedisScript;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DistributedLockServiceTest {
    private static final String KEY = "job-lock:test";
    private static final Duration TTL = Duration.ofSeconds(30);

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    @InjectMocks
    private DistributedLockService lockService;

    @Test
    void should_return_a_token_when_the_lock_is_free() {
        givenSetIfAbsentReturns(true);

        Optional<String> token = lockService.tryAcquire(KEY, TTL);

        assertThat(token).isPresent();
        verify(valueOperations).setIfAbsent(KEY, token.get(), TTL);
    }

    @Test
    void should_return_empty_when_the_lock_is_already_held() {
        givenSetIfAbsentReturns(false);

        assertThat(lockService.tryAcquire(KEY, TTL)).isEmpty();
    }

    @Test
    void should_return_empty_when_redis_returns_null() {
        givenSetIfAbsentReturns(null);

        assertThat(lockService.tryAcquire(KEY, TTL)).isEmpty();
    }

    @Test
    void should_use_a_different_token_for_each_acquire() {
        givenSetIfAbsentReturns(true);

        String first = lockService.tryAcquire(KEY, TTL).orElseThrow();
        String second = lockService.tryAcquire(KEY, TTL).orElseThrow();

        assertThat(first).isNotEqualTo(second);
    }

    @Test
    void should_run_the_release_script_with_the_key_and_token() {
        lockService.release(KEY, "my-token");

        verify(redisTemplate).execute(any(RedisScript.class), eq(List.of(KEY)), eq("my-token"));
    }

    @Test
    void should_not_throw_when_release_fails() {
        when(redisTemplate.execute(any(RedisScript.class), eq(List.of(KEY)), eq("my-token")))
            .thenThrow(new RedisConnectionFailureException("Redis is down"));

        assertThatCode(() -> lockService.release(KEY, "my-token")).doesNotThrowAnyException();
    }

    private void givenSetIfAbsentReturns(Boolean result) {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.setIfAbsent(eq(KEY), anyString(), eq(TTL))).thenReturn(result);
    }
}
