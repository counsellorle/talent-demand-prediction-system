package com.njivt.talent.prediction.service;

import com.njivt.talent.prediction.domain.AsyncTask;
import com.njivt.talent.prediction.domain.TaskStatus;
import com.njivt.talent.prediction.repository.AsyncTaskRepository;
import com.njivt.talent.prediction.repository.InMemoryAsyncTaskRepository;

/**
 * T-034/T-036 / AC-28/29：异步任务进度服务。
 * - submit 幂等：同一 taskType+bizKey 复用任务，不重复创建；
 * - markRunning/updateProgress/markDone/markFailed：显式状态流转；
 * - retry 重置为 PENDING 并累加重试次数（失败保留上下文可重试，ADR-07）。
 */
public class AsyncTaskService {

    private final AsyncTaskRepository repository;

    public AsyncTaskService(AsyncTaskRepository repository) {
        this.repository = repository;
    }

    /** 默认构造：内存仓储（便于无 Redis 环境使用）。 */
    public AsyncTaskService() {
        this(new InMemoryAsyncTaskRepository());
    }

    public AsyncTask submit(String taskType, String bizKey) {
        AsyncTask existing = repository.findByBizKey(taskType, bizKey);
        if (existing != null) return existing;
        // 主键分配交给仓储：内存实现预分配自增，JDBC 实现插入后回填（避免重启后 id 从 1 重来撞主键）
        Long id = repository.nextId();
        AsyncTask task = new AsyncTask(id, taskType, bizKey);
        return repository.save(task);
    }

    public AsyncTask getById(Long id) {
        AsyncTask task = repository.findById(id);
        if (task == null) throw new IllegalArgumentException("任务不存在: " + id);
        return task;
    }

    public void markRunning(Long id) {
        AsyncTask t = getById(id);
        t.setStatus(TaskStatus.RUNNING);
        repository.save(t);
    }

    public void updateProgress(Long id, int progress) {
        AsyncTask t = getById(id);
        t.setProgress(progress);
        repository.save(t);
    }

    public void markDone(Long id) {
        AsyncTask t = getById(id);
        t.setStatus(TaskStatus.DONE);
        t.setProgress(100);
        t.setErrorContext(null);
        repository.save(t);
    }

    public void markFailed(Long id, String errorContext) {
        AsyncTask t = getById(id);
        t.setStatus(TaskStatus.FAILED);
        t.setErrorContext(errorContext);
        repository.save(t);
    }

    public void retry(Long id) {
        AsyncTask t = getById(id);
        t.setStatus(TaskStatus.PENDING);
        t.setProgress(0);
        t.setRetryCount(t.getRetryCount() + 1);
        repository.save(t);
    }

    /** 记录任务结果摘要（JSON 文本），供前端在完成态回显 runId/入库计数等。 */
    public void updatePayload(Long id, String payload) {
        AsyncTask t = getById(id);
        t.setPayload(payload);
        repository.save(t);
    }
}
