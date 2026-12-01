package com.njivt.talent.ai.tag.repository;

import com.njivt.talent.ai.tag.domain.SkillTag;
import com.njivt.talent.ai.tag.domain.TagStatus;

import java.util.List;
import java.util.Optional;

/**
 * 标签仓储（T-027）。真实 MySQL 用 JdbcSkillTagRepository（V3 skill_tag），
 * 无 DB 环境默认 InMemorySkillTagRepository。
 */
public interface SkillTagRepository {
    SkillTag save(SkillTag tag);
    Optional<SkillTag> findById(Long id);
    List<SkillTag> findAll();
    List<SkillTag> findByStatus(TagStatus status);
}
