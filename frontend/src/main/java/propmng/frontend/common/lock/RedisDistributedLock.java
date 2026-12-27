package propmng.frontend.common.lock;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Distributed lock berbasis Redis untuk memastikan job terjadwal (@Scheduled)
 * tidak dieksekusi ganda oleh beberapa instance aplikasi.
 */
@Component
public class RedisDistributedLock {

    private static final String KEY_PREFIX = "propmng:lock:";
    private static final DefaultRedisScript<Long> UNLOCK_SCRIPT = new DefaultRedisScript<>(
        "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else return 0 end",
        Long.class
    );

    private final StringRedisTemplate redisTemplate;

    public RedisDistributedLock(StringRedisTemplate redisTemplate) {
        this.redisTemplate = Objects.requireNonNull(redisTemplate, "redisTemplate wajib diisi");
    }

    /**
     * Menjalankan tugas jika lock berhasil diperoleh, lalu melepaskan lock secara aman.
     *
     * @return true jika lock diperoleh dan tugas dijalankan; false jika sedang dikunci instance lain
     */
    public boolean executeWithLock(String lockName, Duration ttl, Runnable task) {
        Objects.requireNonNull(lockName, "lockName wajib diisi");
        Objects.requireNonNull(ttl, "ttl wajib diisi");
        Objects.requireNonNull(task, "task wajib diisi");

        String key = KEY_PREFIX + lockName;
        String token = UUID.randomUUID().toString();
        Boolean acquired = redisTemplate.opsForValue().setIfAbsent(key, token, ttl);
        if (!Boolean.TRUE.equals(acquired)) {
            return false;
        }
        try {
            task.run();
            return true;
        } finally {
            redisTemplate.execute(UNLOCK_SCRIPT, List.of(key), token);
        }
    }
}
