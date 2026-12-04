package com.njivt.talent.curriculum.domain;

import java.time.LocalDateTime;
import java.util.List;

/** 专业调整建议【REQ-15】【INV-04】【AC-20/21】对应 V7 adjustment 表。 */
public class Adjustment {
    private Long id;
    private int year;
    /** 变更类型：ADD 新增 / MODIFY 调整 / SUSPEND 暂停（V12，原型按类型分组展示） */
    private String changeType;
    /** 优先级：HIGH / MEDIUM / LOW（按真实需求规模确定性排序，非人为指定） */
    private String priority;
    /** 影响专业或方向 */
    private String targetMajor;
    private String suggestion;
    /** 数据依据：需求量、覆盖率等可追溯事实（INV-11） */
    private String basis;
    private List<String> projectList;
    private List<String> sourceRefs;
    private String status;
    /** 确认人账号（令牌 sub，避免使用伪造的数值 id） */
    private String confirmedBy;
    private Long confirmerId;
    private LocalDateTime confirmedAt;
    private LocalDateTime createdAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public int getYear() { return year; }
    public void setYear(int year) { this.year = year; }
    public String getChangeType() { return changeType; }
    public void setChangeType(String changeType) { this.changeType = changeType; }
    public String getPriority() { return priority; }
    public void setPriority(String priority) { this.priority = priority; }
    public String getTargetMajor() { return targetMajor; }
    public void setTargetMajor(String targetMajor) { this.targetMajor = targetMajor; }
    public String getBasis() { return basis; }
    public void setBasis(String basis) { this.basis = basis; }
    public String getSuggestion() { return suggestion; }
    public void setSuggestion(String suggestion) { this.suggestion = suggestion; }
    public List<String> getProjectList() { return projectList; }
    public void setProjectList(List<String> projectList) { this.projectList = projectList; }
    public List<String> getSourceRefs() { return sourceRefs; }
    public void setSourceRefs(List<String> sourceRefs) { this.sourceRefs = sourceRefs; }
    public String getStatus() { return status; }
    public String getConfirmedBy() { return confirmedBy; }
    public void setConfirmedBy(String confirmedBy) { this.confirmedBy = confirmedBy; }
    public void setStatus(String status) { this.status = status; }
    public Long getConfirmerId() { return confirmerId; }
    public void setConfirmerId(Long confirmerId) { this.confirmerId = confirmerId; }
    public LocalDateTime getConfirmedAt() { return confirmedAt; }
    public void setConfirmedAt(LocalDateTime confirmedAt) { this.confirmedAt = confirmedAt; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
