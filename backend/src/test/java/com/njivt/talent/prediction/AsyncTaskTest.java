package com.njivt.talent.prediction;

import com.njivt.talent.prediction.domain.AsyncTask;
import com.njivt.talent.prediction.domain.TaskStatus;
import com.njivt.talent.prediction.repository.AsyncTaskRepository;
import com.njivt.talent.prediction.repository.InMemoryAsyncTaskRepository;
import com.njivt.talent.prediction.service.AsyncTaskService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * T-034/T-036 / AC-28/29（先证后码）：异步任务提交后有进度反馈、完成后显式结束；
 * 失败显式暴露状态并保留上下文可重试（ADR-07/08）。
 */
class AsyncTaskTest {

    private AsyncTaskService service;

    @BeforeEach
    void setUp() {
        AsyncTaskRepository repository = new InMemoryAsyncTaskRepository();
        service = new AsyncTaskService(repository);
    }

    @Test
    void AC_28_任务提交后可查询进度() {
        AsyncTask task = service.submit("PREDICT", "skill#v1");
        assertEquals(TaskStatus.PENDING, task.getStatus());
        assertEquals(0, task.getProgress());

        service.markRunning(task.getId());
        service.updateProgress(task.getId(), 50);
        AsyncTask queried = service.getById(task.getId());
        assertEquals(TaskStatus.RUNNING, queried.getStatus());
        assertEquals(50, queried.getProgress());
    }

    @Test
    void AC_28_任务完成后显式结束() {
        AsyncTask task = service.submit("PREDICT", "skill#v1");
        service.markRunning(task.getId());
        service.markDone(task.getId());
        AsyncTask queried = service.getById(task.getId());
        assertEquals(TaskStatus.DONE, queried.getStatus());
        assertEquals(100, queried.getProgress());
    }

    @Test
    void AC_29_任务失败显式暴露并保留上下文() {
        AsyncTask task = service.submit("PREDICT", "skill#v1");
        service.markFailed(task.getId(), "大模型网关超时: trace=abc");
        AsyncTask queried = service.getById(task.getId());
        assertEquals(TaskStatus.FAILED, queried.getStatus());
        assertNotNull(queried.getErrorContext());
        assertTrue(queried.getErrorContext().contains("大模型网关超时"));
    }

    @Test
    void AC_28_重复幂等键不产生重复任务() {
        AsyncTask first = service.submit("PREDICT", "skill#v1");
        AsyncTask second = service.submit("PREDICT", "skill#v1");
        assertEquals(first.getId(), second.getId(), "同一幂等键应复用任务");
    }

    @Test
    void AC_29_失败任务可重试重置状态() {
        AsyncTask task = service.submit("PREDICT", "skill#v1");
        service.markFailed(task.getId(), "临时失败");
        service.retry(task.getId());
        AsyncTask queried = service.getById(task.getId());
        assertEquals(TaskStatus.PENDING, queried.getStatus());
        assertEquals(1, queried.getRetryCount());
    }
}
