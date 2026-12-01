package com.njivt.talent.curriculum.domain;

/** 项目案例【REQ-14】【AC-19】对应 V4 project_case 表。 */
public class ProjectCase {
    private Long id;
    private String caseName;
    private String phase;
    private String description;
    private String resourceUrl;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getCaseName() { return caseName; }
    public void setCaseName(String caseName) { this.caseName = caseName; }
    public String getPhase() { return phase; }
    public void setPhase(String phase) { this.phase = phase; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getResourceUrl() { return resourceUrl; }
    public void setResourceUrl(String resourceUrl) { this.resourceUrl = resourceUrl; }
}
