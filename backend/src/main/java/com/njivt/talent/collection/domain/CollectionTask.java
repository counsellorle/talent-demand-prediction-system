package com.njivt.talent.collection.domain;

import java.util.Date;

/**
 * 采集任务领域实体（T-013）。字段对应 collection_task 表（db-design.md 5.1.2）。
 */
public class CollectionTask {
    private Long id;
    private String taskName;
    private Long sourceId;
    private CollectionTaskMode mode;
    private String cronExpr;
    private String status;
    private Date lastRunAt;
    private String sourceType;
    private String legalBasis;
    private Long createdBy;
    private Date createdAt;
    private Date updatedAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getTaskName() { return taskName; }
    public void setTaskName(String taskName) { this.taskName = taskName; }
    public Long getSourceId() { return sourceId; }
    public void setSourceId(Long sourceId) { this.sourceId = sourceId; }
    public CollectionTaskMode getMode() { return mode; }
    public void setMode(CollectionTaskMode mode) { this.mode = mode; }
    public String getCronExpr() { return cronExpr; }
    public void setCronExpr(String cronExpr) { this.cronExpr = cronExpr; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Date getLastRunAt() { return lastRunAt; }
    public void setLastRunAt(Date lastRunAt) { this.lastRunAt = lastRunAt; }
    public String getSourceType() { return sourceType; }
    public void setSourceType(String sourceType) { this.sourceType = sourceType; }
    public String getLegalBasis() { return legalBasis; }
    public void setLegalBasis(String legalBasis) { this.legalBasis = legalBasis; }
    public Long getCreatedBy() { return createdBy; }
    public void setCreatedBy(Long createdBy) { this.createdBy = createdBy; }
    public Date getCreatedAt() { return createdAt; }
    public void setCreatedAt(Date createdAt) { this.createdAt = createdAt; }
    public Date getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Date updatedAt) { this.updatedAt = updatedAt; }
}
