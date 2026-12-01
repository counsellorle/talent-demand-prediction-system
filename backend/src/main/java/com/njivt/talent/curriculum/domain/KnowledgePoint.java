package com.njivt.talent.curriculum.domain;

/** 知识技能点【REQ-13】【AC-18】对应 V4 knowledge_point 表。 */
public class KnowledgePoint {
    private Long id;
    private String pointName;
    private Long courseId;
    private Long tagId;
    private String mappingStatus;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getPointName() { return pointName; }
    public void setPointName(String pointName) { this.pointName = pointName; }
    public Long getCourseId() { return courseId; }
    public void setCourseId(Long courseId) { this.courseId = courseId; }
    public Long getTagId() { return tagId; }
    public void setTagId(Long tagId) { this.tagId = tagId; }
    public String getMappingStatus() { return mappingStatus; }
    public void setMappingStatus(String mappingStatus) { this.mappingStatus = mappingStatus; }
}
