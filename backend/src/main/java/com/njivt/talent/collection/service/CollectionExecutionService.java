package com.njivt.talent.collection.service;

import com.njivt.talent.collection.domain.CollectionEvent;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * T-014/T-015/T-016 采集执行领域逻辑（ADR-07）。
 * 职责：幂等键去重、失败重试（≤3 次）后进死信队列、失败保留上下文；成功则标记入库。
 * 说明：本类承载与中间件无关的领域规则；RocketMQ 生产者/消费者为薄适配层，
 *      本机暂无 MQ 容器，适配层待部署环境就绪后接入（不引入新的存储组件）。
 *      模板导入（Excel）与接口接入在适配层归一为 CollectionEvent 后走同一执行链。
 */
public class CollectionExecutionService {
    private static final int MAX_RETRY = 3;

    private final Set<String> processedKeys = ConcurrentHashMap.newKeySet();
    private final Map<String, Integer> retryCounts = new ConcurrentHashMap<>();
    private final Map<String, String> deadLetters = new ConcurrentHashMap<>();

    public CollectionOutcome execute(CollectionEvent event) {
        if (event == null || event.getIdempotentKey() == null || event.getIdempotentKey().trim().isEmpty()) {
            return CollectionOutcome.failed("幂等键缺失");
        }
        String key = event.getIdempotentKey();

        // 已进入死信的键：直接返回死信状态，不再重试
        if (deadLetters.containsKey(key)) {
            return CollectionOutcome.deadLetter(deadLetters.get(key));
        }

        // 幂等：已成功处理的键直接跳过，不重复入库
        if (processedKeys.contains(key)) {
            return CollectionOutcome.duplicate();
        }

        // 数据源不可达：显式失败并累计重试，超限进死信（AC-04 不静默跳过）
        if (!event.isSourceReachable()) {
            int attempts = retryCounts.merge(key, 1, Integer::sum);
            String context = "数据源不可达: key=" + key + ", sourceType=" + event.getSourceType()
                    + ", attempts=" + attempts;
            if (attempts >= MAX_RETRY) {
                deadLetters.put(key, context);
                return CollectionOutcome.deadLetter(context);
            }
            return CollectionOutcome.failed(context);
        }

        // 成功：标记已处理并入库
        processedKeys.add(key);
        retryCounts.remove(key);
        return CollectionOutcome.success();
    }
}
