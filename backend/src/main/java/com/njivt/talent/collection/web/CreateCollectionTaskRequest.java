package com.njivt.talent.collection.web;

import com.njivt.talent.collection.domain.CollectionTaskMode;

/**
 * T-013 HTTP 请求体（边界对象）。控制器负责转换为服务层 Command。
 */
public class CreateCollectionTaskRequest {
    private String taskName;
    private Long sourceId;
    private CollectionTaskMode mode;
    private String cronExpr;
    private String sourceType;
    private String legalBasis;
    /** 数据源配置 JSON（如 {"adapter":"EXCEL_DATASET","path":"/opt/talent/data/x.xlsx","limit":5000}）。 */
    private String sourceConfig;
    private Long createdBy;

    public String getTaskName() { return taskName; }
    public void setTaskName(String taskName) { this.taskName = taskName; }
    public Long getSourceId() { return sourceId; }
    public void setSourceId(Long sourceId) { this.sourceId = sourceId; }
    public CollectionTaskMode getMode() { return mode; }
    public void setMode(CollectionTaskMode mode) { this.mode = mode; }
    public String getCronExpr() { return cronExpr; }
    public void setCronExpr(String cronExpr) { this.cronExpr = cronExpr; }
    public String getSourceType() { return sourceType; }
    public void setSourceType(String sourceType) { this.sourceType = sourceType; }
    public String getLegalBasis() { return legalBasis; }
    public void setLegalBasis(String legalBasis) { this.legalBasis = legalBasis; }
    public String getSourceConfig() { return sourceConfig; }
    public void setSourceConfig(String sourceConfig) { this.sourceConfig = sourceConfig; }
    public Long getCreatedBy() { return createdBy; }
    public void setCreatedBy(Long createdBy) { this.createdBy = createdBy; }
}
