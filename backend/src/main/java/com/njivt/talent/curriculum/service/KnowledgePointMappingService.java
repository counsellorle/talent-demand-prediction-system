package com.njivt.talent.curriculum.service;

import com.njivt.talent.ai.tag.domain.SkillTag;
import com.njivt.talent.ai.tag.repository.SkillTagRepository;
import com.njivt.talent.ai.tag.service.SkillEvidenceRepository;
import com.njivt.talent.curriculum.domain.KnowledgePoint;
import com.njivt.talent.curriculum.repository.KnowledgePointRepository;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 知识点与技能分析结果的对齐（AC-18）。
 *
 * 规则是**确定性、可解释**的，不调用大模型：
 * 1. 别名优先：每个知识点声明候选技能（如"MySQL 索引与事务"→ MySQL），按声明顺序取第一个在标签库中存在的；
 * 2. 精确同名：知识点名本身就是一个技能标签；
 * 3. 包含匹配：标签名出现在知识点名中（取最长标签，避免"测试"抢走"自动化测试"）。
 * 命中后写入 tag_id + MAPPED + 依据（含采集出现次数与置信度）；未命中保持 UNMAPPED 并写明原因，
 * 绝不用空映射冒充"已关联"。
 */
public class KnowledgePointMappingService {

    /** 知识点 → 候选技能标签（与采集词表一致，保证依据来自真实数据）。 */
    private static final Map<String, List<String>> ALIASES;

    static {
        Map<String, List<String>> map = new LinkedHashMap<String, List<String>>();
        map.put("Java 语言基础", Arrays.asList("Java"));
        map.put("Python 数据处理", Arrays.asList("Python"));
        map.put("算法与数据结构", Arrays.asList("算法"));
        map.put("Vue 组件化开发", Arrays.asList("Vue", "Element UI"));
        map.put("前端交互编程", Arrays.asList("JavaScript", "TypeScript"));
        map.put("前后端分离与接口联调", Arrays.asList("Node.js", "Java"));
        map.put("SQL 查询与优化", Arrays.asList("SQL"));
        map.put("MySQL 索引与事务", Arrays.asList("MySQL", "PostgreSQL", "Oracle"));
        map.put("缓存与消息中间件", Arrays.asList("Redis", "Kafka", "RabbitMQ", "MongoDB"));
        map.put("Spring Boot 微服务开发", Arrays.asList("Spring Boot", "Spring Cloud", "Spring", "微服务"));
        map.put("容器化部署", Arrays.asList("Docker"));
        map.put("Kubernetes 编排与运维", Arrays.asList("Kubernetes", "运维", "Linux"));
        map.put("自动化测试", Arrays.asList("自动化测试", "测试"));
        map.put("持续集成与交付", Arrays.asList("Jenkins", "Git"));
        map.put("性能与安全测试", Arrays.asList("网络安全", "测试"));
        map.put("数据分析与可视化", Arrays.asList("数据分析", "数据挖掘"));
        map.put("机器学习建模", Arrays.asList("机器学习", "深度学习"));
        map.put("大数据处理", Arrays.asList("大数据", "Spark", "Hadoop", "Flink"));
        map.put("需求调研与用户故事", Arrays.asList("产品经理"));
        map.put("原型与交互设计", Arrays.asList("UI设计"));
        map.put("项目协作与版本管理", Arrays.asList("Git"));
        // V8 基线知识点
        map.put("软件需求分析与设计", Arrays.asList("产品经理"));
        map.put("AI 辅助编码与测试", Arrays.asList("自动化测试", "测试"));
        map.put("AI 协同研发流程", Arrays.asList("Git", "微服务"));
        ALIASES = Collections.unmodifiableMap(map);
    }

    private final KnowledgePointRepository points;
    private final SkillTagRepository tags;
    private final SkillEvidenceRepository evidence;

    public KnowledgePointMappingService(KnowledgePointRepository points, SkillTagRepository tags,
                                        SkillEvidenceRepository evidence) {
        this.points = points;
        this.tags = tags;
        this.evidence = evidence;
    }

    /**
     * 执行对齐，返回逐条结果。重复执行幂等：已映射且标签仍存在的点保持原映射。
     */
    public MappingReport apply() {
        Map<String, SkillTag> tagByName = new LinkedHashMap<String, SkillTag>();
        for (SkillTag tag : tags.findAll()) {
            if (tag.getTagName() != null && !tagByName.containsKey(tag.getTagName())) {
                tagByName.put(tag.getTagName(), tag);
            }
        }
        Map<String, Integer> counts = evidence.countsByName();
        int totalEvidence = 0;
        for (Integer c : counts.values()) {
            totalEvidence += c == null ? 0 : c;
        }

        List<MappingDetail> details = new ArrayList<MappingDetail>();
        int mapped = 0;
        for (KnowledgePoint point : points.findAll()) {
            SkillTag matched = match(point.getPointName(), tagByName);
            MappingDetail detail = new MappingDetail(point.getId(), point.getPointName(), null, null, null);
            if (matched == null) {
                String reason = reasonOf(point.getPointName(), tagByName);
                point.setTagId(null);
                point.setMappingStatus("UNMAPPED");
                point.setMappingNote(reason);
                points.save(point);
                detail.mappingStatus = "UNMAPPED";
                detail.note = reason;
            } else {
                Integer count = counts.get(matched.getTagName());
                double confidence = totalEvidence <= 0 || count == null ? 0d
                        : Math.round(count * 10000.0 / totalEvidence) / 10000.0;
                String note = "对齐技能标签「" + matched.getTagName() + "」：采集样本出现 "
                        + (count == null ? 0 : count) + " 次，置信度 " + confidence;
                point.setTagId(matched.getId());
                point.setMappingStatus("MAPPED");
                point.setMappingNote(note);
                points.save(point);
                mapped++;
                detail.tagId = matched.getId();
                detail.tagName = matched.getTagName();
                detail.mappingStatus = "MAPPED";
                detail.note = note;
            }
            details.add(detail);
        }
        return new MappingReport(mapped, details.size() - mapped, details.size(), details,
                tagByName.size(), totalEvidence);
    }

    private SkillTag match(String pointName, Map<String, SkillTag> tagByName) {
        if (pointName == null) {
            return null;
        }
        List<String> candidates = ALIASES.get(pointName.trim());
        if (candidates != null) {
            for (String candidate : candidates) {
                SkillTag tag = tagByName.get(candidate);
                if (tag != null) {
                    return tag;
                }
            }
        }
        SkillTag exact = tagByName.get(pointName.trim());
        if (exact != null) {
            return exact;
        }
        SkillTag longest = null;
        for (SkillTag tag : tagByName.values()) {
            String name = tag.getTagName();
            if (name == null || name.length() < 2) {
                continue;
            }
            if (pointName.contains(name) && (longest == null || name.length() > longest.getTagName().length())) {
                longest = tag;
            }
        }
        return longest;
    }

    private String reasonOf(String pointName, Map<String, SkillTag> tagByName) {
        if (tagByName.isEmpty()) {
            return "标签库为空：采集数据中尚无技能记录，请先执行一次数据采集";
        }
        List<String> candidates = ALIASES.get(pointName == null ? "" : pointName.trim());
        if (candidates == null) {
            return "未配置对齐规则，且知识点名与现有技能标签无匹配";
        }
        return "未找到匹配技能标签：" + String.join(" / ", candidates)
                + "（当前标签库 " + tagByName.size() + " 个）";    }

    /** 对齐结果明细。 */
    public static class MappingDetail {
        private final Long pointId;
        private final String pointName;
        private Long tagId;
        private String tagName;
        private String mappingStatus;
        private String note;

        public MappingDetail(Long pointId, String pointName, Long tagId, String tagName, String note) {
            this.pointId = pointId;
            this.pointName = pointName;
            this.tagId = tagId;
            this.tagName = tagName;
            this.note = note;
        }
        public Long getPointId() { return pointId; }
        public String getPointName() { return pointName; }
        public Long getTagId() { return tagId; }
        public String getTagName() { return tagName; }
        public String getMappingStatus() { return mappingStatus; }
        public String getNote() { return note; }
    }

    /** 对齐结果汇总。 */
    public static class MappingReport {
        private final int mappedCount;
        private final int unmappedCount;
        private final int totalCount;
        private final List<MappingDetail> details;
        private final int tagLibrarySize;
        private final int evidenceTotal;
        /** 本次对齐顺带新建的技能标签数（由控制器在聚合后回填）。 */
        private int newTags;

        public MappingReport(int mappedCount, int unmappedCount, int totalCount,
                             List<MappingDetail> details, int tagLibrarySize, int evidenceTotal) {
            this.mappedCount = mappedCount;
            this.unmappedCount = unmappedCount;
            this.totalCount = totalCount;
            this.details = details;
            this.tagLibrarySize = tagLibrarySize;
            this.evidenceTotal = evidenceTotal;
        }
        public int getMappedCount() { return mappedCount; }
        public int getUnmappedCount() { return unmappedCount; }
        public int getTotalCount() { return totalCount; }
        public List<MappingDetail> getDetails() { return details; }
        public int getTagLibrarySize() { return tagLibrarySize; }
        public int getEvidenceTotal() { return evidenceTotal; }
        public int getNewTags() { return newTags; }
        public void setNewTags(int newTags) { this.newTags = newTags; }
    }
}
