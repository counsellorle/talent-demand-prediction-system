package com.njivt.talent.auth;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.concurrent.TimeUnit;

/**
 * P2：Redis 登录限流（多实例 / 重启不失忆）。
 *
 * <p>两个键：
 * <ul>
 *   <li>{@code talent:login:fail:<账号>}：窗口期内失败次数，INCR 后首次设置 TTL（窗口）；</li>
 *   <li>{@code talent:login:lock:<账号>}：锁定标记，存在即拒绝比对。</li>
 * </ul>
 * 账号做小写归一，避免 Teacher01 / teacher01 各算一份。</p>
 */
public class RedisLoginAttemptLimiter implements LoginAttemptLimiter {

    private static final String FAIL_PREFIX = "talent:login:fail:";
    private static final String LOCK_PREFIX = "talent:login:lock:";

    private final ObjectProvider<StringRedisTemplate> templateProvider;
    private final int maxFailures;
    private final long windowMinutes;
    private final long lockMinutes;

    public RedisLoginAttemptLimiter(ObjectProvider<StringRedisTemplate> templateProvider,
                                    int maxFailures, int lockMinutes) {
        this.templateProvider = templateProvider;
        this.maxFailures = Math.max(1, maxFailures);
        this.lockMinutes = Math.max(1, lockMinutes);
        this.windowMinutes = this.lockMinutes;
    }

    @Override
    public boolean isLocked(String username) {
        String v = template().opsForValue().get(LOCK_PREFIX + key(username));
        return v != null;
    }

    @Override
    public void recordFailure(String username) {
        String k = key(username);
        StringRedisTemplate t = template();
        Long count = t.opsForValue().increment(FAIL_PREFIX + k);
        if (count != null && count == 1L) {
            t.expire(FAIL_PREFIX + k, windowMinutes, TimeUnit.MINUTES);
        }
        if (count != null && count >= maxFailures) {
            t.opsForValue().set(LOCK_PREFIX + k, String.valueOf(System.currentTimeMillis()),
                    lockMinutes, TimeUnit.MINUTES);
            t.delete(FAIL_PREFIX + k);
        }
    }

    @Override
    public void reset(String username) {
        StringRedisTemplate t = template();
        String k = key(username);
        t.delete(FAIL_PREFIX + k);
        t.delete(LOCK_PREFIX + k);
    }

    private StringRedisTemplate template() {
        StringRedisTemplate t = templateProvider.getIfAvailable();
        if (t == null) {
            throw new IllegalStateException(
                    "登录限流配置为 redis，但 RedisTemplate 不可用（检查 spring.redis 配置）");
        }
        return t;
    }

    private static String key(String username) {
        return username == null ? "" : username.trim().toLowerCase(java.util.Locale.ROOT);
    }
}
