package com.njivt.talent.collection.repository;

import com.njivt.talent.collection.domain.CollectionRun;

import java.util.List;

/**
 * 采集执行记录仓储（M7 / AC-04）。
 */
public interface CollectionRunRepository {
    CollectionRun save(CollectionRun run);
    CollectionRun findById(Long id);
    List<CollectionRun> findRecent(Long taskId, int limit);
}
