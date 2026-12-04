package com.njivt.talent.ai.tag.service;

import com.njivt.talent.ai.tag.domain.SkillTag;
import com.njivt.talent.ai.tag.domain.TagStatus;
import com.njivt.talent.ai.tag.repository.SkillTagRepository;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 技能标签聚合（AC-18 的"技能分析结果"落地环节）。
 *
 * 把采集入库的 skill 记录按技能名去重登记为 skill_tag（PENDING，待人工确认，符合 AC-10 不自动归并），
 * 置信度 = 该技能出现次数 / 全部技能出现次数。已存在的标签不覆盖（保留人工校正结果）。
 * 这样知识点映射才有真实标签可关联，也避免了"标签库重启就空"的问题。
 */
public class SkillTagAggregationService {

    private final SkillTagRepository tagRepository;
    private final SkillEvidenceRepository evidenceRepository;
    private final String sourceChannel;

    public SkillTagAggregationService(SkillTagRepository tagRepository,
                                      SkillEvidenceRepository evidenceRepository,
                                      String sourceChannel) {
        this.tagRepository = tagRepository;
        this.evidenceRepository = evidenceRepository;
        this.sourceChannel = sourceChannel == null || sourceChannel.trim().isEmpty()
                ? "公开招聘数据集" : sourceChannel;
    }

    /**
     * 增量登记标签，返回本次新建数量。
     */
    public int aggregate() {
        Map<String, Integer> counts = evidenceRepository.countsByName();
        if (counts.isEmpty()) {
            return 0;
        }
        Map<String, Long> existing = new LinkedHashMap<String, Long>();
        List<SkillTag> all = tagRepository.findAll();
        for (SkillTag tag : all) {
            if (tag.getTagName() != null && !existing.containsKey(tag.getTagName())) {
                existing.put(tag.getTagName(), tag.getId());
            }
        }
        int total = 0;
        for (Integer c : counts.values()) {
            total += c == null ? 0 : c;
        }
        String collectedAt = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date());
        int created = 0;
        for (Map.Entry<String, Integer> e : counts.entrySet()) {
            if (existing.containsKey(e.getKey())) {
                continue;
            }
            double confidence = total <= 0 ? 0d
                    : BigDecimal.valueOf(e.getValue())
                    .divide(BigDecimal.valueOf(total), 4, RoundingMode.HALF_UP).doubleValue();
            SkillTag tag = new SkillTag(null, e.getKey(), "SKILL", null,
                    "采集职位描述命中技能词：" + e.getKey(),
                    confidence, sourceChannel, collectedAt, "skill:aggregate#" + e.getKey());
            SkillTag saved = tagRepository.save(tag);
            existing.put(saved.getTagName(), saved.getId());
            created++;
        }
        return created;
    }

    /** 当前标签库规模（用于执行摘要）。 */
    public int tagCount() {
        return tagRepository.findAll().size();
    }

    /** 标签是否处于待确认状态（PENDING），供页面提示人工确认（AC-10）。 */
    public static String statusOf(SkillTag tag) {
        TagStatus status = tag.getStatus();
        return status == null ? TagStatus.PENDING.name() : status.name();
    }
}
