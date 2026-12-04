package com.njivt.talent.collection.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.njivt.talent.ai.tag.service.SkillTagAggregationService;
import com.njivt.talent.collection.domain.CollectionRun;
import com.njivt.talent.collection.domain.CollectionTask;
import com.njivt.talent.collection.repository.CollectionTaskRepository;
import com.njivt.talent.common.exception.BusinessException;
import com.njivt.talent.common.exception.ErrorCode;
import com.njivt.talent.curriculum.service.KnowledgePointMappingService;
import com.njivt.talent.prediction.domain.AsyncTask;
import com.njivt.talent.prediction.service.AsyncTaskService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;

/**
 * 采集异步执行（AC-28/29）。
 *
 * 原来 POST /tasks/{id}/run 同步跑完全程（上万行约十几秒），HTTP 容易超时、页面也只能空转。
 * 现在改为：提交后立即返回 taskId，后台线程池执行，进度写 async_task，前端轮询。
 * 约束：
 * - 同一采集任务不允许并发执行（避免同源重复抓取与主键竞争），重复提交显式拒绝；
 * - 队列满时拒绝而不是无限堆积（ThreadPoolExecutor AbortPolicy → E400 明确提示）；
 * - 失败上下文写入 async_task.error_context，不静默丢失（AC-29）；
 * - 成功后顺带做技能标签聚合与知识点对齐，把"采集→技能分析→课程映射"闭环跑通。
 */
public class CollectionJobService {

    private static final Logger log = LoggerFactory.getLogger(CollectionJobService.class);
    public static final String TASK_TYPE = "COLLECT";

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final CollectionRunner runner;
    private final CollectionTaskRepository taskRepository;
    private final AsyncTaskService asyncTasks;
    private final SkillTagAggregationService tagAggregation;
    private final KnowledgePointMappingService mappingService;
    private final ExecutorService executor;

    /** taskId → asyncTaskId，用于并发互斥与结果回查。 */
    private final Map<Long, Long> running = new ConcurrentHashMap<Long, Long>();

    public CollectionJobService(CollectionRunner runner, CollectionTaskRepository taskRepository,
                                AsyncTaskService asyncTasks, SkillTagAggregationService tagAggregation,
                                KnowledgePointMappingService mappingService, ExecutorService executor) {
        this.runner = runner;
        this.taskRepository = taskRepository;
        this.asyncTasks = asyncTasks;
        this.tagAggregation = tagAggregation;
        this.mappingService = mappingService;
        this.executor = executor;
    }

    /** 提交一次异步采集，立即返回任务（PENDING→RUNNING）。 */
    public AsyncTask submit(Long taskId, Long operatorId, boolean predict) {
        CollectionTask task = taskRepository.findById(taskId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "采集任务不存在: " + taskId));
        Long inFlight = running.get(task.getId());
        if (inFlight != null) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR,
                    "该任务正在执行中（异步任务 #" + inFlight + "），请等待本次采集结束");
        }
        if (task.getLegalBasis() == null || task.getLegalBasis().trim().isEmpty()) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR,
                    "任务未填写合法性与合规使用说明（AC-03），拒绝执行采集");
        }

        AsyncTask async = asyncTasks.submit(TASK_TYPE, "task:" + taskId + "#" + System.currentTimeMillis());
        asyncTasks.markRunning(async.getId());
        asyncTasks.updatePayload(async.getId(), toJson(params(taskId, operatorId, predict)));
        running.put(taskId, async.getId());
        try {
            executor.execute(() -> execute(async.getId(), taskId, operatorId, predict));
        } catch (RejectedExecutionException e) {
            running.remove(taskId);
            asyncTasks.markFailed(async.getId(), "采集队列已满，请稍后重试");
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "采集队列已满，请稍后重试");
        }
        return asyncTasks.getById(async.getId());
    }

    /** 当前是否有该任务的采集在跑（供接口回显）。 */
    public Long runningTaskId(Long taskId) {
        return running.get(taskId);
    }

    private void execute(Long asyncId, Long taskId, Long operatorId, boolean predict) {
        try {
            CollectionRun run = runner.run(taskId, operatorId, predict, (percent, stage) -> {
                try {
                    asyncTasks.updateProgress(asyncId, percent);
                } catch (RuntimeException e) {
                    // 进度写入失败不应中断采集本身
                    log.warn("进度写入失败: asyncId={}, percent={}, err={}", asyncId, percent, e.getMessage());
                }
            });

            int mapped = 0;
            int unmapped = 0;
            int newTags = 0;
            String mappingError = null;
            if (run != null && !"FAILED".equals(run.getStatus())) {
                try {
                    newTags = tagAggregation.aggregate();
                    KnowledgePointMappingService.MappingReport report = mappingService.apply();
                    mapped = report.getMappedCount();
                    unmapped = report.getUnmappedCount();
                } catch (RuntimeException e) {
                    // 采集已成功，后续对齐失败不回滚数据，但要如实记录
                    mappingError = "技能标签/知识点对齐失败：" + e.getMessage();
                    log.warn("采集后对齐失败: runId={}, err={}", run.getId(), e.getMessage());
                }
            }

            Map<String, Object> result = new LinkedHashMap<String, Object>();
            result.put("taskId", taskId);
            result.put("predict", predict);
            if (run != null) {
                result.put("runId", run.getId());
                result.put("runStatus", run.getStatus());
                result.put("fetchedCount", run.getFetchedCount());
                result.put("insertedCount", run.getInsertedCount());
                result.put("duplicateCount", run.getDuplicateCount());
                result.put("rejectedCount", run.getRejectedCount());
                result.put("entityCount", run.getEntityCount());
                result.put("positionCount", run.getPositionCount());
            }
            result.put("newSkillTags", newTags);
            result.put("mappedPoints", mapped);
            result.put("unmappedPoints", unmapped);
            if (mappingError != null) {
                result.put("mappingError", mappingError);
            }
            asyncTasks.updatePayload(asyncId, toJson(result));

            if (run != null && "FAILED".equals(run.getStatus())) {
                asyncTasks.markFailed(asyncId, run.getErrorMessage() == null ? "采集失败" : run.getErrorMessage());
            } else {
                asyncTasks.markDone(asyncId);
            }
        } catch (RuntimeException e) {
            log.warn("异步采集失败: taskId={}, err={}", taskId, e.getMessage());
            asyncTasks.markFailed(asyncId, e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
        } finally {
            running.remove(taskId);
        }
    }

    private Map<String, Object> params(Long taskId, Long operatorId, boolean predict) {
        Map<String, Object> params = new LinkedHashMap<String, Object>();
        params.put("taskId", taskId);
        params.put("operatorId", operatorId);
        params.put("predict", predict);
        return params;
    }

    private String toJson(Map<String, Object> value) {
        try {
            return MAPPER.writeValueAsString(value);
        } catch (Exception e) {
            return "{}";
        }
    }
}
