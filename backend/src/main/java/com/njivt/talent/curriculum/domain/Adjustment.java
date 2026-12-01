package com.njivt.talent.curriculum.domain;

import java.time.LocalDateTime;
import java.util.List;

/** 专业调整建议【REQ-15】【INV-04】【AC-20/21】对应 V7 adjustment 表。 */
public class Adjustment {
    private Long id;
    private int year;
    private String suggestion;
    private List<String> projectList;
    private List<String> sourceRefs;
    private String status;
    private Long confirmerId;
    private LocalDateTime confirmedAt;
    private LocalDateTime createdAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public int getYear() { return year; }
    public void setYear(int year) { this.year = year; }
    public String getSuggestion() { return suggestion; }
    public void setSuggestion(String suggestion) { this.suggestion = suggestion; }
    public List<String> getProjectList() { return projectList; }
    public void setProjectList(List<String> projectList) { this.projectList = projectList; }
    public List<String> getSourceRefs() { return sourceRefs; }
    public void setSourceRefs(List<String> sourceRefs) { this.sourceRefs = sourceRefs; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Long getConfirmerId() { return confirmerId; }
    public void setConfirmerId(Long confirmerId) { this.confirmerId = confirmerId; }
    public LocalDateTime getConfirmedAt() { return confirmedAt; }
    public void setConfirmedAt(LocalDateTime confirmedAt) { this.confirmedAt = confirmedAt; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
