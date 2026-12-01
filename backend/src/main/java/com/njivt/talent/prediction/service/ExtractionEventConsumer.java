package com.njivt.talent.prediction.service;

import com.njivt.talent.prediction.domain.ConsumeOutcome;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * T-028 / AC-28/29：新岗位入库事件触发技能抽取（ADR-07）。
 * 幂等键 = 岗位ID + Prompt版本；失败进重试（≤3 次）后进死信，失败保留上下文，不静默跳过。
 * 本类承载与中间件无关的领域规则；RocketMQ 消费者为薄适配层（本机暂无 MQ 容器，待部署接入）。
 */
public class ExtractionEventConsumer {

    private static final int MAX_RETRY = 3;

    /** 抽取事件：幂等键、岗位、描述、抽取依赖（大模型网关）是否可达。 */
    public static class ExtractionEvent {
        private final String idempotentKey;
        private final String position;
        private final String description;
        private final boolean reachable;

        public ExtractionEvent(String idempotentKey, String position, String description, boolean reachable) {
            this.idempotentKey = idempotentKey;
            this.position = position;
            this.description = description;
            this.reachable = reachable;
        }
        public String getIdempotentKey() { return idempotentKey; }
        public String getPosition() { return position; }
        public String getDescription() { return description; }
        public boolean isReachable() { return reachable; }
    }

    private final Set<String> processed = ConcurrentHashMap.newKeySet();
    private final Map<String, Integer> retries = new ConcurrentHashMap<String, Integer>();
    private final Map<String, String> deadLetters = new ConcurrentHashMap<String, String>();

    public ConsumeOutcome consume(ExtractionEvent event) {
        if (event == null || event.getIdempotentKey() == null || event.getIdempotentKey().trim().isEmpty()) {
            return ConsumeOutcome.failed("幂等键缺失");
        }
        String key = event.getIdempotentKey();
        if (deadLetters.containsKey(key)) {
            return ConsumeOutcome.deadLetter(deadLetters.get(key));
        }
        if (processed.contains(key)) {
            return ConsumeOutcome.duplicate();
        }
        if (!event.isReachable()) {
            int attempts = retries.merge(key, 1, Integer::sum);
            String ctx = "抽取失败: key=" + key + ", position=" + event.getPosition()
                    + ", attempts=" + attempts;
            if (attempts >= MAX_RETRY) {
                deadLetters.put(key, ctx);
                return ConsumeOutcome.deadLetter(ctx);
            }
            return ConsumeOutcome.failed(ctx);
        }
        processed.add(key);
        retries.remove(key);
        return ConsumeOutcome.success();
    }
}
