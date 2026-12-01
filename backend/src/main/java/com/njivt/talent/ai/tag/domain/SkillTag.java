package com.njivt.talent.ai.tag.domain;

/**
 * 技能标签领域对象（对应 V3 skill_tag 表，含 INV-01 溯源三字段）。
 */
public class SkillTag {
    private final Long id;
    private final String tagName;
    private final String tagType;
    private final Long sourcePositionId;
    private final String rawText;
    private final Double confidence;
    private final String sourceChannel;
    private final String collectedAt;
    private final String sourceRef;
    private final TagStatus status;
    private final Long correctedBy;

    public SkillTag(Long id, String tagName, String tagType, Long sourcePositionId, String rawText,
                    Double confidence, String sourceChannel, String collectedAt, String sourceRef) {
        this(id, tagName, tagType, sourcePositionId, rawText, confidence, sourceChannel,
                collectedAt, sourceRef, TagStatus.PENDING, null);
    }

    public SkillTag(Long id, String tagName, String tagType, Long sourcePositionId, String rawText,
                    Double confidence, String sourceChannel, String collectedAt, String sourceRef,
                    TagStatus status, Long correctedBy) {
        this.id = id;
        this.tagName = tagName;
        this.tagType = tagType;
        this.sourcePositionId = sourcePositionId;
        this.rawText = rawText;
        this.confidence = confidence;
        this.sourceChannel = sourceChannel;
        this.collectedAt = collectedAt;
        this.sourceRef = sourceRef;
        this.status = status;
        this.correctedBy = correctedBy;
    }

    public SkillTag withId(Long newId) {
        return new SkillTag(newId, tagName, tagType, sourcePositionId, rawText, confidence,
                sourceChannel, collectedAt, sourceRef, status, correctedBy);
    }

    public SkillTag withStatus(TagStatus newStatus, Long corrector) {
        return new SkillTag(id, tagName, tagType, sourcePositionId, rawText, confidence,
                sourceChannel, collectedAt, sourceRef, newStatus, corrector);
    }

    public SkillTag withName(String newName, Long corrector) {
        return new SkillTag(id, newName, tagType, sourcePositionId, rawText, confidence,
                sourceChannel, collectedAt, sourceRef, TagStatus.CORRECTED, corrector);
    }

    public Long getId() { return id; }
    public String getTagName() { return tagName; }
    public String getTagType() { return tagType; }
    public Long getSourcePositionId() { return sourcePositionId; }
    public String getRawText() { return rawText; }
    public Double getConfidence() { return confidence; }
    public String getSourceChannel() { return sourceChannel; }
    public String getCollectedAt() { return collectedAt; }
    public String getSourceRef() { return sourceRef; }
    public TagStatus getStatus() { return status; }
    public Long getCorrectedBy() { return correctedBy; }
}
