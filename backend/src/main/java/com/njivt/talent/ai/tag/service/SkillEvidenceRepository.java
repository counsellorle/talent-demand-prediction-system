package com.njivt.talent.ai.tag.service;

import java.util.Map;

/**
 * 技能证据来源（AC-18：知识点映射必须有真实采集数据支撑）。
 * 返回「技能名 → 出现次数」，来自采集入库的 skill 表；内存模式下为空，
 * 映射服务据此如实报告"没有可对齐的技能数据"，而不是凭空编一个映射。
 */
public interface SkillEvidenceRepository {

    Map<String, Integer> countsByName();

    /** 证据总量（用于给置信度做归一化）。 */
    default int total() {
        int sum = 0;
        for (Integer v : countsByName().values()) {
            if (v != null) {
                sum += v;
            }
        }
        return sum;
    }
}
