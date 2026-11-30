package com.njivt.talent.collection.repository;

import com.njivt.talent.collection.domain.CollectionTask;

import java.util.List;
import java.util.Optional;

/**
 * 采集任务仓储接口（T-013）。M1 阶段提供内存实现便于无 MySQL 环境验证；
 * 后续接 MyBatis-Plus 时替换实现即可，服务层不变（依赖倒置）。
 */
public interface CollectionTaskRepository {
    CollectionTask save(CollectionTask task);
    Optional<CollectionTask> findById(Long id);
    List<CollectionTask> findAll();
}
