package com.njivt.talent.collection.domain;

/**
 * 采集事件（T-014/ADR-07）。幂等键约定：数据源+日期（见 plan 第10章）。
 */
public class CollectionEvent {
    private final String idempotentKey;
    private final String sourceType;
    private final boolean sourceReachable;

    public CollectionEvent(String idempotentKey, String sourceType, boolean sourceReachable) {
        this.idempotentKey = idempotentKey;
        this.sourceType = sourceType;
        this.sourceReachable = sourceReachable;
    }

    public String getIdempotentKey() { return idempotentKey; }
    public String getSourceType() { return sourceType; }
    public boolean isSourceReachable() { return sourceReachable; }
}
