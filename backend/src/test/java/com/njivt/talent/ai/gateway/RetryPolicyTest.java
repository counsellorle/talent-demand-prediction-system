package com.njivt.talent.ai.gateway;

import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * T-020 验证：有限重试策略。
 * 失败显式——重试耗尽后原样抛出异常，不吞异常、不返回默认值。
 */
class RetryPolicyTest {

    @Test
    void succeedsAfterTransientFailures() {
        RetryPolicy policy = new RetryPolicy(3);
        AtomicInteger calls = new AtomicInteger();
        String result = policy.execute(() -> {
            if (calls.incrementAndGet() < 3) throw new IllegalStateException("瞬时失败");
            return "ok";
        });
        assertEquals("ok", result);
        assertEquals(3, calls.get(), "应在第3次尝试成功");
    }

    @Test
    void exhaustsAttemptsAndRethrows() {
        RetryPolicy policy = new RetryPolicy(2);
        AtomicInteger calls = new AtomicInteger();
        assertThrows(IllegalStateException.class, () -> policy.execute(() -> {
            calls.incrementAndGet();
            throw new IllegalStateException("持续失败");
        }));
        assertEquals(2, calls.get(), "总尝试次数=最大尝试次数，不多不少");
    }

    @Test
    void invalidMaxAttempts_throws() {
        assertThrows(IllegalArgumentException.class, () -> new RetryPolicy(0));
        assertThrows(IllegalArgumentException.class, () -> new RetryPolicy(-1));
    }
}
