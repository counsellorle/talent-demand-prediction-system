package com.njivt.talent.curriculum.domain;

/**
 * 知识技能点【REQ-13】【AC-18】对应 V4 knowledge_point 表（V11 增 mapping_note）。
 * mapping_note 记录"匹配到哪个技能标签、依据是什么"，未映射时写明原因，
 * 用于满足 AC-18 的可解释要求（不以空映射冒充已关联）。
 */
public class KnowledgePoint {
    private Long id;
    private String pointName;
    private Long courseId;
    private Long tagId;
    private String mappingStatus;
    private String mappingNote;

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
    public String getMappingNote() { return mappingNote; }
    public void setMappingNote(String mappingNote) { this.mappingNote = mappingNote; }
}
