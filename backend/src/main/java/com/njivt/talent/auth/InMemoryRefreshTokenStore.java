package com.njivt.talent.auth;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * M6 / T-054：刷新令牌内存实现（测试/联调）。生产用 RedisRefreshTokenStore。
 * 语义：单端有效（同用户新令牌覆盖旧令牌）；过期返回 false。
 */
public class InMemoryRefreshTokenStore implements RefreshTokenStore {

    private static class Entry {
        final String token;
        final long expireAtMs;
        Entry(String token, long expireAtMs) { this.token = token; this.expireAtMs = expireAtMs; }
    }

    private final ConcurrentHashMap<String, Entry> store = new ConcurrentHashMap<>();

    @Override
    public void save(String subject, String refreshToken, long ttlDays) {
        long expireAt = System.currentTimeMillis() + TimeUnit.DAYS.toMillis(Math.max(0, ttlDays));
        store.put(subject, new Entry(refreshToken, expireAt));
    }

    @Override
    public boolean isValid(String subject, String refreshToken) {
        if (subject == null || refreshToken == null) return false;
        Entry e = store.get(subject);
        if (e == null || !e.token.equals(refreshToken)) return false;
        return System.currentTimeMillis() < e.expireAtMs;
    }

    @Override
    public void revoke(String subject) {
        store.remove(subject);
    }
}
