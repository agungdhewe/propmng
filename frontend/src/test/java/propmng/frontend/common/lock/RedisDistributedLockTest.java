package propmng.frontend.common.lock;

import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.RedisScript;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RedisDistributedLockTest {

    @SuppressWarnings("unchecked")
    @Test
    void executeWithLockRunsTaskAndReleasesLockWhenAcquired() {
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        ValueOperations<String, String> valueOps = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.setIfAbsent(eq("propmng:lock:reminder-job"), any(), eq(Duration.ofSeconds(30))))
            .thenReturn(true);

        RedisDistributedLock lock = new RedisDistributedLock(redisTemplate);
        AtomicBoolean executed = new AtomicBoolean(false);

        boolean result = lock.executeWithLock("reminder-job", Duration.ofSeconds(30), () -> executed.set(true));

        assertThat(result).isTrue();
        assertThat(executed).isTrue();
        verify(redisTemplate).execute(any(RedisScript.class), eq(List.of("propmng:lock:reminder-job")), any());
    }

    @SuppressWarnings("unchecked")
    @Test
    void executeWithLockSkipsTaskWhenLockAlreadyHeld() {
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        ValueOperations<String, String> valueOps = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.setIfAbsent(eq("propmng:lock:reminder-job"), any(), eq(Duration.ofSeconds(30))))
            .thenReturn(false);

        RedisDistributedLock lock = new RedisDistributedLock(redisTemplate);
        AtomicBoolean executed = new AtomicBoolean(false);

        boolean result = lock.executeWithLock("reminder-job", Duration.ofSeconds(30), () -> executed.set(true));

        assertThat(result).isFalse();
        assertThat(executed).isFalse();
        verify(redisTemplate, never()).execute(any(RedisScript.class), anyList(), any());
    }
}
