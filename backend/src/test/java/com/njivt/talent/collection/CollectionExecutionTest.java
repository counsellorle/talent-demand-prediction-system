package com.njivt.talent.collection;

import com.njivt.talent.collection.domain.CollectionEvent;
import com.njivt.talent.collection.service.CollectionExecutionService;
import com.njivt.talent.collection.service.CollectionOutcome;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * T-014/T-015/T-016 采集执行链测试（先证后码）。
 * AC-03：采集执行后数据入库；AC-04：数据源不可达时显式失败且不静默跳过；
 * ADR-07：幂等键去重、失败重试≤3次后进死信队列。
 */
class CollectionExecutionTest {

    private CollectionExecutionService service;

    @BeforeEach
    void setUp() {
        service = new CollectionExecutionService();
    }

    private CollectionEvent event(String idempotentKey, boolean reachable) {
        return new CollectionEvent(idempotentKey, "招聘平台公开信息", reachable);
    }

    @Test
    void AC_03_采集执行后数据入库() {
        CollectionOutcome outcome = service.execute(event("source-1#2026-11-30", true));
        assertEquals(CollectionOutcome.Status.SUCCESS, outcome.getStatus());
        assertTrue(outcome.isPersisted());
    }

    @Test
    void ADR_07_重复幂等键不产生重复入库() {
        service.execute(event("source-2#2026-11-30", true));
        CollectionOutcome second = service.execute(event("source-2#2026-11-30", true));
        assertEquals(CollectionOutcome.Status.DUPLICATE_SKIPPED, second.getStatus());
        assertFalse(second.isPersisted());
    }

    @Test
    void AC_04_数据源不可达显式失败且保留上下文() {
        CollectionOutcome outcome = service.execute(event("source-3#2026-11-30", false));
        assertEquals(CollectionOutcome.Status.FAILED, outcome.getStatus());
        assertNotNull(outcome.getErrorContext());
        assertTrue(outcome.getErrorContext().contains("source-3"));
    }

    @Test
    void ADR_07_重试三次后进入死信队列() {
        CollectionEvent ev = event("source-4#2026-11-30", false);
        service.execute(ev);
        service.execute(ev);
        CollectionOutcome third = service.execute(ev);
        // 同一幂等键最多尝试 3 次，第 3 次失败后进死信
        assertEquals(CollectionOutcome.Status.DEAD_LETTER, third.getStatus());
    }
}
