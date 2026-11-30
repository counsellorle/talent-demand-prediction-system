package com.njivt.talent.governance.domain;

import java.math.BigDecimal;
import java.util.List;

/**
 * 质量检测结果（T-017/T-018）。对应 data_quality 表一次检测的输出。
 */
public class QualityResult {
    private final BigDecimal score;
    private final List<QualityIssue> issues;
    private final boolean passed;

    public QualityResult(BigDecimal score, List<QualityIssue> issues, boolean passed) {
        this.score = score;
        this.issues = issues;
        this.passed = passed;
    }

    public BigDecimal getScore() { return score; }
    public List<QualityIssue> getIssues() { return issues; }
    public boolean isPassed() { return passed; }
}
