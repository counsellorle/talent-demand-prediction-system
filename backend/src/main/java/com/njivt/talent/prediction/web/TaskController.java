package com.njivt.talent.prediction.web;

import com.njivt.talent.common.log.TraceContext;
import com.njivt.talent.common.response.ApiResponse;
import com.njivt.talent.prediction.domain.AsyncTask;
import com.njivt.talent.prediction.service.AsyncTaskService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * T-036 / AC-28/29：异步任务进度轮询（ADR-08）。
 * GET /tasks/{id}：进行中返回进度，完成/失败显式返回状态与上下文。
 */
@RestController
@RequestMapping("/api/v1/tasks")
public class TaskController {

    private final AsyncTaskService service;

    public TaskController(AsyncTaskService service) { this.service = service; }

    @GetMapping("/{id}")
    public ApiResponse<TaskView> get(@PathVariable Long id) {
        AsyncTask task = service.getById(id);
        return ApiResponse.ok(TaskView.from(task), TraceContext.get());
    }

    public static class TaskView {
        private final Long id;
        private final String taskType;
        private final String bizKey;
        private final String status;
        private final int progress;
        private final String errorContext;
        private final int retryCount;
        private final String payload;

        public TaskView(Long id, String taskType, String bizKey, String status, int progress,
                        String errorContext, int retryCount, String payload) {
            this.id = id;
            this.taskType = taskType;
            this.bizKey = bizKey;
            this.status = status;
            this.progress = progress;
            this.errorContext = errorContext;
            this.retryCount = retryCount;
            this.payload = payload;
        }
        public Long getId() { return id; }
        public String getTaskType() { return taskType; }
        public String getBizKey() { return bizKey; }
        public String getStatus() { return status; }
        public int getProgress() { return progress; }
        public String getErrorContext() { return errorContext; }
        public int getRetryCount() { return retryCount; }
        public String getPayload() { return payload; }

        static TaskView from(AsyncTask t) {
            return new TaskView(t.getId(), t.getTaskType(), t.getBizKey(), t.getStatus().name(),
                    t.getProgress(), t.getErrorContext(), t.getRetryCount(), t.getPayload());
        }
    }
}
