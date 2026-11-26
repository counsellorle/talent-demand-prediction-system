package com.njivt.talent.ai.cache;

import java.util.Optional;
import java.util.function.Supplier;

/**
 * AI 结果缓存（TTL + 写后失效）。
 * 缓存不作为事实来源，仅加速高频查询（ADR-02/03 组件职责）。
 */
public interface AiResultCache {

    <T> Optional<T> get(String key, Class<T> type);

    <T> T put(String key, T value, long ttlSeconds);

    <T> T computeIfAbsent(String key, Class<T> type, long ttlSeconds, Supplier<T> loader);

    void invalidate(String key);

    /** 写后失效：按前缀清除（如某标签更新后清除相关检索缓存）。 */
    void invalidatePrefix(String prefix);
}
