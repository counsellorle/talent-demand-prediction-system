package com.njivt.talent.prediction.repository;

import com.njivt.talent.prediction.domain.AsyncTask;

import java.util.List;

/**
 * 异步任务仓储（T-034/T-036）。
 */
public interface AsyncTaskRepository {
    AsyncTask save(AsyncTask task);
    AsyncTask findById(Long id);
    AsyncTask findByBizKey(String taskType, String bizKey);
    List<AsyncTask> findAll();

    /**
     * 预分配主键：内存实现返回自增序列；JDBC 实现返回 null 表示"由数据库插入时分配"。
     * 这样服务层无需感知具体实现，也不会在持久化实现下复用 1..N 造成主键冲突。
     */
    default Long nextId() {
        return null;
    }
}
