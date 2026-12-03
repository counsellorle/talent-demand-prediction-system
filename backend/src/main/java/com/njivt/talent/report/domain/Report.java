package com.njivt.talent.report.domain;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * 分析报告实体【REQ-16】【INV-11/12】【AC-22】。
 * 对应 V8.1 report 表；携带来源链路与生成状态，失败原因显式。
 */
public class Report {
    private Long id;
    private String reportName;
    private String reportType;
    private String period;
    private Map<String, String> fileUrls;
    private String sourceRef;
    private ReportStatus status;
    private Long generatedBy;
    private LocalDateTime generatedAt;
    private String failMessage;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getReportName() { return reportName; }
    public void setReportName(String v) { this.reportName = v; }
    public String getReportType() { return reportType; }
    public void setReportType(String v) { this.reportType = v; }
    public String getPeriod() { return period; }
    public void setPeriod(String v) { this.period = v; }
    public Map<String, String> getFileUrls() { return fileUrls; }
    public void setFileUrls(Map<String, String> v) { this.fileUrls = v; }
    public String getSourceRef() { return sourceRef; }
    public void setSourceRef(String v) { this.sourceRef = v; }
    public ReportStatus getStatus() { return status; }
    public void setStatus(ReportStatus v) { this.status = v; }
    public Long getGeneratedBy() { return generatedBy; }
    public void setGeneratedBy(Long v) { this.generatedBy = v; }
    public LocalDateTime getGeneratedAt() { return generatedAt; }
    public void setGeneratedAt(LocalDateTime v) { this.generatedAt = v; }
    public String getFailMessage() { return failMessage; }
    public void setFailMessage(String v) { this.failMessage = v; }
}
