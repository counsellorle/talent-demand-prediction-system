package com.njivt.talent.ai.gateway;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.function.Supplier;

/**
 * 有限重试策略（T-020）。
 * 失败显式：重试耗尽后原样抛出最后一次异常，绝不吞异常或返回默认值。
 * maxAttempts 表示总尝试次数（含首次），必须 >= 1。
 */
public class RetryPolicy {

    private static final Logger log = LoggerFactory.getLogger(RetryPolicy.class);

    private final int maxAttempts;

    public RetryPolicy(int maxAttempts) {
        if (maxAttempts < 1) {
            throw new IllegalArgumentException("maxAttempts 必须 >= 1");
        }
        this.maxAttempts = maxAttempts;
    }

    public <T> T execute(Supplier<T> action) {
        RuntimeException last = null;
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                return action.get();
            } catch (RuntimeException e) {
                last = e;
                if (attempt < maxAttempts) {
                    log.warn("调用失败，第 {}/{} 次重试: {}", attempt, maxAttempts - 1, e.getMessage());
                }
            }
        }
        // 走到这里必然 last != null（maxAttempts >= 1 且每次都抛异常）
        throw last;
    }

    public int getMaxAttempts() { return maxAttempts; }
}
