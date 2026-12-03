package com.njivt.talent.auth;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.concurrent.TimeUnit;

/**
 * M6 / T-054 / ADR-04：刷新令牌 Redis 存储实现（7d TTL）。
 * - 通过 ObjectProvider 延迟获取 StringRedisTemplate：无 Redis 环境未调用时不影响启动；
 * - 同一用户新令牌覆盖旧令牌（单端有效）；
 * - 刷新令牌原文可存（非口令），但键做前缀隔离。
 *
 * 生产启用需配置 app.auth.refresh-store=redis 且 spring.redis.* 可用。
 */
public class RedisRefreshTokenStore implements RefreshTokenStore {

    private static final String KEY_PREFIX = "talent:refresh:";

    private final ObjectProvider<StringRedisTemplate> templateProvider;

    public RedisRefreshTokenStore(ObjectProvider<StringRedisTemplate> templateProvider) {
        this.templateProvider = templateProvider;
    }

    private StringRedisTemplate template() {
        StringRedisTemplate t = templateProvider.getIfAvailable();
        if (t == null) {
            throw new IllegalStateException("刷新令牌存储配置为 redis，但 RedisTemplate 不可用（检查 spring.redis 配置）");
        }
        return t;
    }

    @Override
    public void save(String subject, String refreshToken, long ttlDays) {
        template().opsForValue().set(key(subject), refreshToken,
                Math.max(0, ttlDays), TimeUnit.DAYS);
    }

    @Override
    public boolean isValid(String subject, String refreshToken) {
        if (subject == null || refreshToken == null) return false;
        String stored = template().opsForValue().get(key(subject));
        return stored != null && stored.equals(refreshToken);
    }

    @Override
    public void revoke(String subject) {
        template().delete(key(subject));
    }

    private static String key(String subject) {
        return KEY_PREFIX + subject;
    }
}
