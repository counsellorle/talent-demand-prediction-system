package com.njivt.talent.prediction.domain;

import java.util.Date;

/**
 * 异步任务（T-034/T-036）：进度反馈、失败上下文保留、重试计数。
 * 幂等键 = taskType + bizKey（如 PREDICT + 维度组合#模型版本）。
 */
public class AsyncTask {
    /** 主键由仓储分配：内存实现预分配，JDBC 实现插入后回填（故非 final）。 */
    private Long id;
    private final String taskType;
    private final String bizKey;
    private TaskStatus status;
    private int progress;
    private String errorContext;
    private int retryCount;
    /** 任务参数/结果摘要（JSON 文本，对应 V5 async_task.payload）。采集任务用它回传 runId 与计数。 */
    private String payload;
    private final Date createdAt;
    private Date updatedAt;

    public AsyncTask(Long id, String taskType, String bizKey) {
        this.id = id;
        this.taskType = taskType;
        this.bizKey = bizKey;
        this.status = TaskStatus.PENDING;
        this.progress = 0;
        this.retryCount = 0;
        this.createdAt = new Date();
        this.updatedAt = new Date();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getTaskType() { return taskType; }
    public String getBizKey() { return bizKey; }
    public TaskStatus getStatus() { return status; }
    public int getProgress() { return progress; }
    public String getErrorContext() { return errorContext; }
    public int getRetryCount() { return retryCount; }
    public String getPayload() { return payload; }
    public Date getCreatedAt() { return createdAt; }
    public Date getUpdatedAt() { return updatedAt; }

    public void setStatus(TaskStatus status) { this.status = status; this.updatedAt = new Date(); }
    public void setProgress(int progress) { this.progress = Math.max(0, Math.min(100, progress)); this.updatedAt = new Date(); }
    public void setErrorContext(String errorContext) { this.errorContext = errorContext; this.updatedAt = new Date(); }
    public void setRetryCount(int retryCount) { this.retryCount = retryCount; this.updatedAt = new Date(); }
    public void setPayload(String payload) { this.payload = payload; this.updatedAt = new Date(); }
}
