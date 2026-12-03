package com.njivt.talent.prediction.repository;

import com.njivt.talent.prediction.domain.AsyncTask;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 内存异步任务仓储（无 Redis 环境可验证业务逻辑；后续替换为 Redis/JDBC 实现即可）。
 */
public class InMemoryAsyncTaskRepository implements AsyncTaskRepository {
    private final Map<Long, AsyncTask> store = new ConcurrentHashMap<Long, AsyncTask>();
    private final Map<String, Long> bizKeyIndex = new ConcurrentHashMap<String, Long>();
    private final AtomicLong seq = new AtomicLong(0);

    private static String key(String taskType, String bizKey) {
        return taskType + "#" + bizKey;
    }

    @Override
    public AsyncTask save(AsyncTask task) {
        store.put(task.getId(), task);
        bizKeyIndex.put(key(task.getTaskType(), task.getBizKey()), task.getId());
        return task;
    }

    @Override
    public AsyncTask findById(Long id) { return store.get(id); }

    @Override
    public AsyncTask findByBizKey(String taskType, String bizKey) {
        Long id = bizKeyIndex.get(key(taskType, bizKey));
        return id == null ? null : store.get(id);
    }

    @Override
    public List<AsyncTask> findAll() { return new ArrayList<AsyncTask>(store.values()); }

    @Override
    public Long nextId() { return seq.incrementAndGet(); }}
