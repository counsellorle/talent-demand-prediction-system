package com.njivt.talent.collection.domain;

/**
 * 采集任务配置命令（服务层入参，不依赖 HTTP 类型）。T-013 / REQ-02。
 */
public class CreateCollectionTaskCommand {
    private final String taskName;
    private final Long sourceId;
    private final CollectionTaskMode mode;
    private final String cronExpr;
    private final String sourceType;
    private final String legalBasis;
    private final Long createdBy;

    public CreateCollectionTaskCommand(String taskName, Long sourceId, CollectionTaskMode mode,
                                       String cronExpr, String sourceType, String legalBasis, Long createdBy) {
        this.taskName = taskName;
        this.sourceId = sourceId;
        this.mode = mode;
        this.cronExpr = cronExpr;
        this.sourceType = sourceType;
        this.legalBasis = legalBasis;
        this.createdBy = createdBy;
    }

    public String getTaskName() { return taskName; }
    public Long getSourceId() { return sourceId; }
    public CollectionTaskMode getMode() { return mode; }
    public String getCronExpr() { return cronExpr; }
    public String getSourceType() { return sourceType; }
    public String getLegalBasis() { return legalBasis; }
    public Long getCreatedBy() { return createdBy; }
}
