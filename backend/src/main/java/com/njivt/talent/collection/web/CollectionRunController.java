package com.njivt.talent.collection.web;

import com.njivt.talent.collection.adapter.TabularRecordMapper;
import com.njivt.talent.collection.domain.CollectionRun;
import com.njivt.talent.collection.domain.CollectionTask;
import com.njivt.talent.collection.repository.CollectionRunRepository;
import com.njivt.talent.collection.service.CollectionRunner;
import com.njivt.talent.collection.service.CollectionTaskService;
import com.njivt.talent.common.log.TraceContext;
import com.njivt.talent.common.response.ApiResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 采集执行 API（M7）。
 * - POST /collection/tasks/{id}/run：执行一次采集（可同时用真实数据预测）；
 * - GET  /collection/tasks/{id}/runs：执行历史（含抓取/入库/跳过/拒绝计数）；
 * - GET  /collection/summary：已入库数据概览，直接回答"采到的是什么规模的数据"。
 * 控制器只做参数解析与响应包装，执行与入库在 service 层。
 */
@RestController
@RequestMapping("/api/v1/collection")
public class CollectionRunController {

    private final CollectionRunner runner;
    private final CollectionTaskService taskService;
    private final CollectionRunRepository runRepository;
    private final org.springframework.jdbc.core.JdbcTemplate jdbc; // 仅持久化模式可用，summary 用

    public CollectionRunController(CollectionRunner runner,
                                   CollectionTaskService taskService,
                                   CollectionRunRepository runRepository,
                                   org.springframework.beans.factory.ObjectProvider<org.springframework.jdbc.core.JdbcTemplate> jdbcProvider) {
        this.runner = runner;
        this.taskService = taskService;
        this.runRepository = runRepository;
        this.jdbc = jdbcProvider.getIfAvailable();
    }

    @PostMapping("/tasks/{id}/run")
    public ApiResponse<CollectionRun> run(@PathVariable Long id,
                                          @RequestParam(name = "predict", defaultValue = "false") boolean predict,
                                          @RequestParam(name = "operatorId", required = false) Long operatorId,
                                          javax.servlet.http.HttpServletRequest request) {
        Long user = operatorId;
        if (user == null) {
            Object fromToken = request.getAttribute("userId");
            if (fromToken instanceof Number) {
                user = ((Number) fromToken).longValue();
            }
        }
        return ApiResponse.ok(runner.run(id, user, predict), TraceContext.get());
    }

    @GetMapping("/tasks/{id}/runs")
    public ApiResponse<List<CollectionRun>> runs(@PathVariable Long id,
                                                 @RequestParam(name = "limit", defaultValue = "20") int limit) {
        // 任务不存在时显式 404，而不是返回空列表让人误以为"没执行过"
        CollectionTask task = taskService.getById(id);
        return ApiResponse.ok(runRepository.findRecent(task.getId(), limit), TraceContext.get());
    }

    @GetMapping("/summary")
    public ApiResponse<Map<String, Object>> summary() {
        Map<String, Object> data = new LinkedHashMap<String, Object>();
        data.put("adapters", java.util.Arrays.asList(
                CollectionSourceConfigNames.EXCEL, CollectionSourceConfigNames.CSV, CollectionSourceConfigNames.HTTP));
        data.put("fields", TabularRecordMapper.supportedFields());
        if (jdbc == null) {
            data.put("persistence", "memory");
            data.put("note", "当前为内存模式，采集执行需 APP_PERSISTENCE=jdbc");
            return ApiResponse.ok(data, TraceContext.get());
        }
        data.put("persistence", "jdbc");
        data.put("enterpriseCount", countOf("enterprise"));
        data.put("positionCount", countOf("position"));
        data.put("demandCount", countOf("recruitment_demand"));
        data.put("skillCount", countOf("skill"));
        data.put("taskCount", countOf("collection_task"));
        data.put("runCount", countOf("collection_run"));
        data.put("latestRun", runRepository.findRecent(null, 1).isEmpty()
                ? null : runRepository.findRecent(null, 1).get(0));
        return ApiResponse.ok(data, TraceContext.get());
    }

    private Long countOf(String table) {
        Long v = jdbc.queryForObject("SELECT COUNT(*) FROM `" + table + "`", Long.class);
        return v == null ? 0L : v;
    }

    /** 适配器名称常量，避免控制器重复硬编码字符串。 */
    private static final class CollectionSourceConfigNames {
        private static final String EXCEL = "EXCEL_DATASET";
        private static final String CSV = "CSV_DATASET";
        private static final String HTTP = "HTTP_JSON";
    }
}
