package com.njivt.talent.prediction.web;

import com.njivt.talent.common.log.TraceContext;
import com.njivt.talent.common.response.ApiResponse;
import com.njivt.talent.prediction.domain.AsyncTask;
import com.njivt.talent.prediction.domain.DimensionType;
import com.njivt.talent.prediction.domain.ModelEvaluation;
import com.njivt.talent.prediction.domain.PredictionResult;
import com.njivt.talent.prediction.domain.WarningResult;
import com.njivt.talent.prediction.repository.PredictionResultRepository;
import com.njivt.talent.prediction.service.AsyncTaskService;
import com.njivt.talent.prediction.service.ModelEvaluationService;
import com.njivt.talent.prediction.service.PredictionDashboardService;
import com.njivt.talent.prediction.service.PredictionOrchestrationService;
import com.njivt.talent.prediction.service.WarningService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * M3 预测 API（T-031~T-035 / REQ-08~11 / AC-12~16/28/29）。
 * 控制器仅解析请求、调用服务、包装响应，不写业务逻辑。
 */
@RestController
@RequestMapping("/api/v1")
public class PredictionController {

    private static final Logger log = LoggerFactory.getLogger(PredictionController.class);

    private final PredictionOrchestrationService orchestration;
    private final PredictionDashboardService dashboard;
    private final WarningService warningService;
    private final ModelEvaluationService evaluationService;
    private final AsyncTaskService taskService;
    private final PredictionResultRepository resultRepository;

    public PredictionController(PredictionOrchestrationService orchestration,
                                PredictionDashboardService dashboard,
                                WarningService warningService,
                                ModelEvaluationService evaluationService,
                                AsyncTaskService taskService) {
        this(orchestration, dashboard, warningService, evaluationService, taskService, null);
    }

    /** 全参构造（含结果仓储，用于 GET /predictions 查询）。Spring 注入此构造器。 */
    @Autowired
    public PredictionController(PredictionOrchestrationService orchestration,
                                PredictionDashboardService dashboard,
                                WarningService warningService,
                                ModelEvaluationService evaluationService,
                                AsyncTaskService taskService,
                                PredictionResultRepository resultRepository) {
        this.orchestration = orchestration;
        this.dashboard = dashboard;
        this.warningService = warningService;
        this.evaluationService = evaluationService;
        this.taskService = taskService;
        this.resultRepository = resultRepository;
    }

    /**
     * T-034 / AC-28：触发预测。创建异步任务并返回 taskId，编排在主线程同步执行示意
     * （生产环境由 XXL-Job/RocketMQ 消费者驱动，适配层待部署接入；领域规则一致）。
     */
    @PostMapping("/predictions/run")
    public ApiResponse<RunResponse> run(@RequestBody RunPredictionRequest req) {
        DimensionType dim = req.dimensionType();
        String bizKey = dim.name() + "#v1";
        AsyncTask task = taskService.submit("PREDICT", bizKey);
        try {
            taskService.markRunning(task.getId());
            taskService.updateProgress(task.getId(), 30);
            PredictionResult result = orchestration.run(dim, req.toSamples());
            taskService.updateProgress(task.getId(), 100);
            taskService.markDone(task.getId());
            log.info("prediction run done: taskId={}, resultId={}", task.getId(), result.getId());
            return ApiResponse.ok(new RunResponse(task.getId(), TaskView.from(task)), TraceContext.get());
        } catch (RuntimeException e) {
            taskService.markFailed(task.getId(), e.getMessage());
            log.warn("prediction run failed: taskId={}, reason={}", task.getId(), e.getMessage());
            throw new com.njivt.talent.common.exception.BusinessException(
                    com.njivt.talent.common.exception.ErrorCode.INTERNAL_ERROR,
                    "预测失败: " + e.getMessage());
        }
    }

    /** T-031/T-035 / AC-14：查询预测结果库。 */
    @GetMapping("/predictions")
    public ApiResponse<List<PredictionResult>> list(
            @RequestParam(required = false) String dimension) {
        if (resultRepository == null) {
            return ApiResponse.ok(java.util.Collections.<PredictionResult>emptyList(), TraceContext.get());
        }
        if (dimension == null || dimension.trim().isEmpty()) {
            return ApiResponse.ok(resultRepository.findAll(), TraceContext.get());
        }
        return ApiResponse.ok(resultRepository.findByDimension(DimensionType.valueOf(dimension.toUpperCase())),
                TraceContext.get());
    }

    /** T-032 / AC-15：预警输出（数据不完整或未配置阈值时不出预警，显式提示）。 */
    @GetMapping("/predictions/warnings")
    public ApiResponse<WarningResult> warnings(
            @RequestParam(required = false) String dimension) {
        DimensionType dim = dimension == null || dimension.trim().isEmpty()
                ? DimensionType.SKILL : DimensionType.valueOf(dimension.toUpperCase());
        // 候选必须来自真实预测趋势：此前固定传空列表，导致阈值配置后仍永远无预警
        PredictionDashboardService.Snapshot snap = dashboard.snapshot(dim);
        List<WarningService.WarningCandidate> candidates = snap == null
                ? java.util.Collections.<WarningService.WarningCandidate>emptyList()
                : dashboard.warningCandidates(snap.getTrend());
        WarningResult result = warningService.evaluate(dim, candidates);
        return ApiResponse.ok(result, TraceContext.get());
    }

    /** T-033 / AC-16：模型评估记录。 */
    @PostMapping("/predictions/evaluate")
    public ApiResponse<ModelEvaluation> evaluate(@RequestBody EvaluateRequest req) {
        ModelEvaluation ev = evaluationService.record(req.getModelCode(), req.getModelVersion(),
                req.getPeriod(), req.getResultSummary(), req.getEvaluatedBy());
        return ApiResponse.ok(ev, TraceContext.get());
    }

    /** T-035 / AC-05/13/14：看板快照（无数据时 data=null，前端显式空态）。 */
    @GetMapping("/analytics/prediction")
    public ApiResponse<PredictionDashboardService.Snapshot> snapshot(
            @RequestParam(required = false) String dimension) {
        DimensionType dim = dimension == null || dimension.trim().isEmpty()
                ? null : DimensionType.valueOf(dimension.toUpperCase());
        return ApiResponse.ok(dashboard.snapshot(dim), TraceContext.get());
    }

    /** 运行响应：taskId + 任务视图。 */
    public static class RunResponse {
        private final Long taskId;
        private final TaskView task;
        public RunResponse(Long taskId, TaskView task) { this.taskId = taskId; this.task = task; }
        public Long getTaskId() { return taskId; }
        public TaskView getTask() { return task; }
    }

    /** 任务视图（轻量 DTO）。 */
    public static class TaskView {
        private final Long id;
        private final String status;
        private final int progress;
        private final String errorContext;
        public TaskView(Long id, String status, int progress, String errorContext) {
            this.id = id; this.status = status; this.progress = progress; this.errorContext = errorContext;
        }
        public Long getId() { return id; }
        public String getStatus() { return status; }
        public int getProgress() { return progress; }
        public String getErrorContext() { return errorContext; }
        static TaskView from(AsyncTask t) {
            return new TaskView(t.getId(), t.getStatus().name(), t.getProgress(), t.getErrorContext());
        }
    }

    /** 评估请求体。 */
    public static class EvaluateRequest {
        private String modelCode;
        private String modelVersion;
        private String period;
        private String resultSummary;
        private Long evaluatedBy;
        public String getModelCode() { return modelCode; }
        public void setModelCode(String v) { this.modelCode = v; }
        public String getModelVersion() { return modelVersion; }
        public void setModelVersion(String v) { this.modelVersion = v; }
        public String getPeriod() { return period; }
        public void setPeriod(String v) { this.period = v; }
        public String getResultSummary() { return resultSummary; }
        public void setResultSummary(String v) { this.resultSummary = v; }
        public Long getEvaluatedBy() { return evaluatedBy; }
        public void setEvaluatedBy(Long v) { this.evaluatedBy = v; }
    }
}
