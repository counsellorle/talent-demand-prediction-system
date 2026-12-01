package com.njivt.talent.ai.tag;

import com.njivt.talent.ai.tag.domain.SkillTag;
import com.njivt.talent.ai.tag.domain.TagStatus;
import com.njivt.talent.ai.tag.repository.SkillTagRepository;
import com.njivt.talent.common.exception.BusinessException;
import com.njivt.talent.common.exception.ErrorCode;

import java.util.List;

/**
 * 标签服务（T-027）：新增、维护、校正、待确认管理。
 * AC-10：无对应标签的抽取结果保持 PENDING，不自动归并。
 */
public class SkillTagService {

    private final SkillTagRepository repository;

    public SkillTagService(SkillTagRepository repository) { this.repository = repository; }

    /** 新增抽取结果：默认 PENDING，等待人工确认（不自动归并）。 */
    public SkillTag create(SkillTag tag) {
        return repository.save(tag);
    }

    /** 确认标签。 */
    public SkillTag updateStatus(Long id, TagStatus status, Long operatorId) {
        SkillTag existing = require(id);
        return repository.save(existing.withStatus(status, operatorId));
    }

    /** 校正标签名：校正后状态置 CORRECTED（AC-09）。 */
    public SkillTag updateName(Long id, String newName, Long operatorId) {
        SkillTag existing = require(id);
        return repository.save(existing.withName(newName, operatorId));
    }

    public List<SkillTag> listAll() { return repository.findAll(); }

    public List<SkillTag> listByStatus(TagStatus status) { return repository.findByStatus(status); }

    private SkillTag require(Long id) {
        return repository.findById(id).orElseThrow(
                () -> new BusinessException(ErrorCode.NOT_FOUND, "标签不存在: " + id));
    }
}
