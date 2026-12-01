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
}
