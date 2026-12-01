package com.njivt.talent.prediction;

import com.njivt.talent.prediction.domain.ConsumeOutcome;
import com.njivt.talent.prediction.service.ExtractionEventConsumer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * T-028 / AC-28/29：新岗位入库事件触发抽取；幂等键（岗位ID+Prompt版本）；
 * 失败进重试与死信，显式暴露不静默跳过（ADR-07）。
 */
class ExtractionConsumerTest {

    private ExtractionEventConsumer consumer;

    @BeforeEach
    void setUp() {
        consumer = new ExtractionEventConsumer();
    }

    private ExtractionEventConsumer.ExtractionEvent event(String key, boolean reachable) {
        return new ExtractionEventConsumer.ExtractionEvent(key, "Java开发工程师", "负责Java后端", reachable);
    }

    @Test
    void AC_28_抽取任务提交后成功处理() {
        ConsumeOutcome outcome = consumer.consume(event("pos-1#v1", true));
        assertEquals(ConsumeOutcome.Status.SUCCESS, outcome.getStatus());
        assertTrue(outcome.isPersisted());
    }

    @Test
    void AC_28_重复幂等键不重复抽取() {
        consumer.consume(event("pos-2#v1", true));
        ConsumeOutcome second = consumer.consume(event("pos-2#v1", true));
        assertEquals(ConsumeOutcome.Status.DUPLICATE_SKIPPED, second.getStatus());
        assertFalse(second.isPersisted());
    }

    @Test
    void AC_29_抽取失败显式暴露并保留上下文() {
        ConsumeOutcome outcome = consumer.consume(event("pos-3#v1", false));
        assertEquals(ConsumeOutcome.Status.FAILED, outcome.getStatus());
        assertNotNull(outcome.getErrorContext());
        assertTrue(outcome.getErrorContext().contains("pos-3"));
    }

    @Test
    void AC_29_重试三次后进入死信() {
        ExtractionEventConsumer.ExtractionEvent ev = event("pos-4#v1", false);
        consumer.consume(ev);
        consumer.consume(ev);
        ConsumeOutcome third = consumer.consume(ev);
        assertEquals(ConsumeOutcome.Status.DEAD_LETTER, third.getStatus());
    }
}
