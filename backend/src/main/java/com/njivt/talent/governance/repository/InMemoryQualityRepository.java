package com.njivt.talent.governance.repository;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 质量数据内存仓储（M1 无 MySQL 环境验证用）。
 * 真实持久化由 MyBatis 实现替换（db-design.md V3 data_quality / processing_ledger 表已建）。
 */
public class InMemoryQualityRepository implements QualityRepository {
    private final Map<String, Boolean> unresolved = new ConcurrentHashMap<>();
    private final Map<String, List<LedgerEntry>> ledger = new ConcurrentHashMap<>();

    private String key(String bizType, Long bizId) {
        return bizType + "#" + bizId;
    }

    @Override
    public void saveQuality(String bizType, Long bizId, BigDecimal score, boolean hasUnresolvedIssues) {
        unresolved.put(key(bizType, bizId), hasUnresolvedIssues);
    }

    @Override
    public void appendLedger(String bizType, Long bizId, String action, String detail) {
        ledger.computeIfAbsent(key(bizType, bizId), k -> new ArrayList<>())
                .add(new LedgerEntry(bizType, bizId, action, detail));
    }

    @Override
    public List<LedgerEntry> findLedger(String bizType, Long bizId) {
        List<LedgerEntry> entries = ledger.get(key(bizType, bizId));
        return entries == null ? new ArrayList<>() : new ArrayList<>(entries);
    }

    @Override
    public void markResolved(String bizType, Long bizId) {
        unresolved.put(key(bizType, bizId), false);
    }

    @Override
    public boolean hasUnresolvedIssues(String bizType, Long bizId) {
        return Boolean.TRUE.equals(unresolved.get(key(bizType, bizId)));
    }
}
