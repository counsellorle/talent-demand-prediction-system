package com.njivt.talent.collection.service;

import com.njivt.talent.collection.domain.CollectionTask;
import com.njivt.talent.collection.domain.CollectionTaskMode;
import com.njivt.talent.collection.domain.CreateCollectionTaskCommand;
import com.njivt.talent.collection.repository.CollectionTaskRepository;
import com.njivt.talent.common.exception.BusinessException;
import com.njivt.talent.common.exception.ErrorCode;

import java.util.Arrays;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * T-013 采集任务配置服务层：承载业务规则，不依赖 HTTP 类型。
 * 规则来源：REQ-02（定时/增量/手工补录标识、来源合法性说明）、INV-09（仅合法公开数据源）。
 */
public class CollectionTaskService {
    private final CollectionTaskRepository repository;

    /** INV-09 / DEP-01：合法公开数据源类型白名单。非公开渠道一律拒绝（OPEN-06 已收敛）。 */
    private static final Set<String> LEGAL_PUBLIC_SOURCE_TYPES = new HashSet<>(Arrays.asList(
            "公开渠道", "招聘平台公开信息", "行业资料", "统计公开数据", "采购人提供资料", "数据集文件"));

    public CollectionTaskService(CollectionTaskRepository repository) {
        this.repository = repository;
    }

    public CollectionTask create(CreateCollectionTaskCommand cmd) {
        validate(cmd);

        CollectionTask task = new CollectionTask();
        task.setTaskName(cmd.getTaskName());
        task.setSourceId(cmd.getSourceId());
        task.setMode(cmd.getMode());
        task.setCronExpr(cmd.getCronExpr());
        task.setSourceType(cmd.getSourceType());
        task.setLegalBasis(cmd.getLegalBasis());
        task.setSourceConfig(cmd.getSourceConfig());
        task.setCreatedBy(cmd.getCreatedBy());
        task.setStatus("IDLE");
        Date now = new Date();
        task.setCreatedAt(now);
        task.setUpdatedAt(now);
        return repository.save(task);
    }

    public CollectionTask getById(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "采集任务不存在: " + id));
    }

    public List<CollectionTask> listAll() {
        return repository.findAll();
    }

    private void validate(CreateCollectionTaskCommand cmd) {
        if (cmd == null) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "请求为空");
        }
        if (isBlank(cmd.getTaskName())) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "taskName 缺失");
        }
        if (cmd.getSourceId() == null) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "sourceId 缺失");
        }
        if (cmd.getMode() == null) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "mode 缺失");
        }
        if (cmd.getMode() == CollectionTaskMode.SCHEDULED && isBlank(cmd.getCronExpr())) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "SCHEDULED 模式须提供 cronExpr");
        }
        if (!LEGAL_PUBLIC_SOURCE_TYPES.contains(cmd.getSourceType())) {
            throw new BusinessException(ErrorCode.DATA_SOURCE_ILLEGAL,
                    "数据源类型非合法公开来源: " + cmd.getSourceType());
        }
        if (isBlank(cmd.getLegalBasis())) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "legalBasis 缺失（须说明来源合法性）");
        }
        if (cmd.getCreatedBy() == null) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "createdBy 缺失");
        }
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
