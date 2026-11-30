package com.njivt.talent.governance.domain;

/**
 * 数据质量问题项（T-017）。对应 data_quality.issues 列表中的元素。
 */
public class QualityIssue {
    public enum IssueType { MISSING, DUPLICATE, ANOMALY }

    private final IssueType type;
    private final String field;
    private final String detail;

    public QualityIssue(IssueType type, String field, String detail) {
        this.type = type;
        this.field = field;
        this.detail = detail;
    }

    public IssueType getType() { return type; }
    public String getField() { return field; }
    public String getDetail() { return detail; }
}
