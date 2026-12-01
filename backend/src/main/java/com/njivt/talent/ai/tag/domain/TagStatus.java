package com.njivt.talent.ai.tag.domain;

/**
 * 标签状态（对应 V3 skill_tag.status）。
 * PENDING 表示无对应标签的抽取结果，须人工确认，不自动归并（AC-10）。
 */
public enum TagStatus {
    PENDING,
    CONFIRMED,
    CORRECTED
}
