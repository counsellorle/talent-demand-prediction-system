package com.njivt.talent.curriculum.domain;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 年度调整报告归档【REQ-15/16】【AC-22】。
 * 归档保留来源链路（INV-11），数据不足时显式标注缺口不伪造达标。
 * T-043 年度报告触发与归档（ADR-07 异步任务调度，本域为薄领域层）。
 */
public class AnnualReport {
    private Long id;
    private int year;
    private int adviceCount;
    private boolean qualified;
    private String gapMessage;
    private List<String> sourceRefs;
    private LocalDateTime archivedAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public int getYear() { return year; }
    public void setYear(int year) { this.year = year; }
    public int getAdviceCount() { return adviceCount; }
    public void setAdviceCount(int adviceCount) { this.adviceCount = adviceCount; }
    public boolean isQualified() { return qualified; }
    public void setQualified(boolean qualified) { this.qualified = qualified; }
    public String getGapMessage() { return gapMessage; }
    public void setGapMessage(String gapMessage) { this.gapMessage = gapMessage; }
    public List<String> getSourceRefs() { return sourceRefs; }
    public void setSourceRefs(List<String> sourceRefs) { this.sourceRefs = sourceRefs; }
    public LocalDateTime getArchivedAt() { return archivedAt; }
    public void setArchivedAt(LocalDateTime archivedAt) { this.archivedAt = archivedAt; }
}
