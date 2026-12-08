package com.njivt.talent.auth;

import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * P2：内存登录限流（单实例 / 测试）。
 *
 * <p>语义：窗口期（默认 15 分钟）内失败达阈值（默认 5 次）即锁定
 * {@code lockMinutes} 分钟；解锁后计数重新开始。成功登录立即清零。</p>
 *
 * <p>多实例部署必须换 {@link RedisLoginAttemptLimiter}，否则每个实例各算一份，
 * 实际阈值被放大为 N 倍。</p>
 */
public class InMemoryLoginAttemptLimiter implements LoginAttemptLimiter {

    private static final class Attempt {
        int failures;
        long windowStart;
        long lockedUntil;
    }

    private final Map<String, Attempt> attempts = new ConcurrentHashMap<String, Attempt>();
    private final int maxFailures;
    private final long windowMillis;
    private final long lockMillis;

    public InMemoryLoginAttemptLimiter(int maxFailures, int lockMinutes) {
        this.maxFailures = Math.max(1, maxFailures);
        this.lockMillis = Math.max(1, lockMinutes) * 60_000L;
        this.windowMillis = this.lockMillis;
    }

    @Override
    public boolean isLocked(String username) {
        Attempt a = attempts.get(key(username));
        if (a == null) return false;
        long now = System.currentTimeMillis();
        if (a.lockedUntil > now) return true;
        if (a.lockedUntil > 0) {
            // 锁已到期：重置窗口
            attempts.remove(key(username));
        }
        return false;
    }

    @Override
    public void recordFailure(String username) {
        String k = key(username);
        long now = System.currentTimeMillis();
        Attempt a = attempts.computeIfAbsent(k, x -> new Attempt());
        synchronized (a) {
            if (a.windowStart == 0 || now - a.windowStart > windowMillis) {
                a.windowStart = now;
                a.failures = 0;
            }
            a.failures++;
            if (a.failures >= maxFailures) {
                a.lockedUntil = now + lockMillis;
            }
        }
        sweep(now);
    }

    @Override
    public void reset(String username) {
        attempts.remove(key(username));
    }

    /** 顺带清理过期条目，避免长期运行后 Map 无界增长。 */
    private void sweep(long now) {
        if (attempts.size() < 1000) return;
        Iterator<Map.Entry<String, Attempt>> it = attempts.entrySet().iterator();
        while (it.hasNext()) {
            Attempt a = it.next().getValue();
            boolean expired;
            synchronized (a) {
                expired = a.lockedUntil <= now && now - a.windowStart > windowMillis;
            }
            if (expired) it.remove();
        }
    }

    private static String key(String username) {
        return username == null ? "" : username.trim().toLowerCase(java.util.Locale.ROOT);
    }
}
