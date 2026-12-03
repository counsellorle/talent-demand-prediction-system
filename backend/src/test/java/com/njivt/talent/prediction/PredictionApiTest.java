package com.njivt.talent.prediction;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.njivt.talent.prediction.domain.AsyncTask;
import com.njivt.talent.prediction.domain.DemandSample;
import com.njivt.talent.prediction.domain.DimensionType;
import com.njivt.talent.prediction.repository.InMemoryPredictionResultRepository;
import com.njivt.talent.prediction.repository.PredictionResultRepository;
import com.njivt.talent.prediction.service.AsyncTaskService;
import com.njivt.talent.prediction.service.ModelEvaluationService;
import com.njivt.talent.prediction.service.PredictionDashboardService;
import com.njivt.talent.prediction.service.PredictionOrchestrationService;
import com.njivt.talent.prediction.service.WarningService;
import com.njivt.talent.prediction.web.PredictionController;
import com.njivt.talent.prediction.web.RunPredictionRequest;
import com.njivt.talent.prediction.web.TaskController;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Arrays;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * T-034/T-035/T-036 API 契约测试（先证后码）：
 * POST /predictions/run、GET /predictions、GET /predictions/warnings、
 * POST /predictions/evaluate、GET /tasks/{id}、GET /analytics/prediction。
 */
class PredictionApiTest {

    private MockMvc mvc;
    private final ObjectMapper mapper = new ObjectMapper();
    private AsyncTaskService taskService;
    private WarningService warningService;

    @BeforeEach
    void setUp() {
        taskService = new AsyncTaskService();
        warningService = new WarningService();
        PredictionResultRepository repo = new InMemoryPredictionResultRepository();
        PredictionOrchestrationService orchestration = new PredictionOrchestrationService(
                new PredictionOrchestrationService.AiInterpreter() {
                    @Override public String interpret(String dimension, String statisticsJson) {
                        return "{\"conclusion\":\"需求上升\",\"highlights\":[\"Java\"],\"sources\":[\"公开招聘平台\"]}";
                    }
                }, repo);
        PredictionDashboardService dashboard = new PredictionDashboardService(repo, warningService);
        ModelEvaluationService evaluation = new ModelEvaluationService();
        PredictionController controller = new PredictionController(
                orchestration, dashboard, warningService, evaluation, taskService);
        mvc = MockMvcBuilders.standaloneSetup(controller, new TaskController(taskService)).build();
    }

    @Test
    void AC_28_运行预测返回任务ID与进度() throws Exception {
        RunPredictionRequest req = new RunPredictionRequest();
        req.setDimension("SKILL");
        req.setSamples(Arrays.asList(
                new RunPredictionRequest.Sample("2026-01", "Java", 100, "公开招聘平台"),
                new RunPredictionRequest.Sample("2026-02", "Java", 130, "公开招聘平台")));

        String body = mvc.perform(post("/api/v1/predictions/run")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.taskId").exists())
                .andReturn().getResponse().getContentAsString();

        com.fasterxml.jackson.databind.JsonNode resp = mapper.readTree(body);
        Long taskId = resp.get("data").get("taskId").asLong();
        mvc.perform(get("/api/v1/tasks/" + taskId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.status").exists());
    }

    @Test
    void AC_15_未配置阈值时预警端点显式提示() throws Exception {
        mvc.perform(get("/api/v1/predictions/warnings"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.warnings").isArray())
                .andExpect(jsonPath("$.data.warnings").isEmpty())
                .andExpect(jsonPath("$.data.reason").value(org.hamcrest.Matchers.containsString("阈值")));
    }

    @Test
    void AC_15_配置阈值后预警来自真实预测趋势() throws Exception {
        warningService.setThreshold(0.10);
        RunPredictionRequest req = new RunPredictionRequest();
        req.setDimension("SKILL");
        req.setSamples(Arrays.asList(
                new RunPredictionRequest.Sample("2026-01", "Java", 100, "公开招聘平台"),
                new RunPredictionRequest.Sample("2026-02", "Java", 130, "公开招聘平台")));
        mvc.perform(post("/api/v1/predictions/run")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(req)))
                .andExpect(jsonPath("$.code").value("0"));

        mvc.perform(get("/api/v1/predictions/warnings").param("dimension", "SKILL"))
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.warnings").isNotEmpty())
                .andExpect(jsonPath("$.data.warnings[0].item").value("2026-02"))
                .andExpect(jsonPath("$.data.warnings[0].level").value("上升预警"));
    }

    @Test
    void AC_14_查询预测结果端点可用() throws Exception {
        mvc.perform(get("/api/v1/predictions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"));
    }

    @Test
    void AC_16_评估端点形成记录() throws Exception {
        String json = "{\"modelCode\":\"DEFAULT_TREND_MODEL\",\"modelVersion\":\"v1\","
                + "\"period\":\"2026-02\",\"resultSummary\":\"功能性判据：可运行可追溯\"}";
        mvc.perform(post("/api/v1/predictions/evaluate")
                        .contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.resultSummary").exists());
    }

    @Test
    void AC_05_看板快照空数据时显式空态() throws Exception {
        mvc.perform(get("/api/v1/analytics/prediction"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data").doesNotExist());
    }
}
