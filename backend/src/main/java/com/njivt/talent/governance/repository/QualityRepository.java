package com.njivt.talent.governance.repository;

import java.math.BigDecimal;
import java.util.List;

/**
 * 质量数据仓储接口（T-017/T-018）。
 * 承载 data_quality（质量评分）与 processing_ledger（处理台账）两类持久化。
 */
public interface QualityRepository {
    /** 记录一次质量评分。 */
    void saveQuality(String bizType, Long bizId, BigDecimal score, boolean hasUnresolvedIssues);

    /** 追加一条处理台账。 */
    void appendLedger(String bizType, Long bizId, String action, String detail);

    /** 查询处理台账。 */
    List<LedgerEntry> findLedger(String bizType, Long bizId);

    /** 将该对象的未处理问题标记为已处理（模拟处理完成）。 */
    void markResolved(String bizType, Long bizId);

    /** 是否存在未处理的质量问题。 */
    boolean hasUnresolvedIssues(String bizType, Long bizId);

    /** 处理台账条目。 */
    class LedgerEntry {
        private final String bizType;
        private final Long bizId;
        private final String action;
        private final String detail;

        public LedgerEntry(String bizType, Long bizId, String action, String detail) {
            this.bizType = bizType;
            this.bizId = bizId;
            this.action = action;
            this.detail = detail;
        }

        public String getBizType() { return bizType; }
        public Long getBizId() { return bizId; }
        public String getAction() { return action; }
        public String getDetail() { return detail; }
    }
}
