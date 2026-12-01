package com.njivt.talent.prediction;

import com.njivt.talent.prediction.domain.DemandSample;
import com.njivt.talent.prediction.domain.DimensionType;
import com.njivt.talent.prediction.domain.PredictionResult;
import com.njivt.talent.prediction.repository.InMemoryPredictionResultRepository;
import com.njivt.talent.prediction.repository.PredictionResultRepository;
import com.njivt.talent.prediction.service.PredictionOrchestrationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * T-030 / AC-12 / AC-14：预测编排完整链路（统计→大模型解读→结构化校验→入库）。
 * 编排服务通过 Bean 调用 ai 门面（ADR-02），测试用 Fake AiGateway 提供受控输出，
 * 不依赖真实大模型；模型输出非法时显式失败，不臆造结果。
 */
class PredictionOrchestrationTest {

    private PredictionOrchestrationService orchestration;
    private PredictionResultRepository repository;
    private FakePredictAi ai;

    static class FakePredictAi implements PredictionOrchestrationService.AiInterpreter {
        String conclusion = "需求上升";
        boolean fail = false;

        @Override
        public String interpret(String dimension, String statisticsJson) {
            if (fail) throw new IllegalStateException("大模型网关不可用");
            return "{\"conclusion\":\"" + conclusion + "\",\"highlights\":[\"Java\"],"
                    + "\"sources\":[\"公开招聘平台\"]}";
        }
    }

    @BeforeEach
    void setUp() {
        repository = new InMemoryPredictionResultRepository();
        ai = new FakePredictAi();
        orchestration = new PredictionOrchestrationService(ai, repository);
    }

    private List<DemandSample> samples() {
        return Arrays.asList(
                new DemandSample("2026-01", "Java", 100, "公开招聘平台"),
                new DemandSample("2026-02", "Java", 130, "公开招聘平台"));
    }

    @Test
    void AC_12_预测编排完整链路产出并入库() {
        PredictionResult result = orchestration.run(DimensionType.SKILL, samples());
        assertNotNull(result);
        assertEquals("需求上升", result.getConclusion());
        assertNotNull(result.getGeneratedAt(), "须带生成时间");
        assertEquals(1, repository.findAll().size(), "结果须写入预测结果库");
    }

    @Test
    void AC_14_预测结果带溯源三字段可追溯() {
        PredictionResult result = orchestration.run(DimensionType.SKILL, samples());
        assertEquals("公开招聘平台", result.getSourceChannel());
        assertNotNull(result.getCollectedAt());
        assertNotNull(result.getSourceRef());
    }

    @Test
    void AC_14_结果可按维度查询() {
        orchestration.run(DimensionType.SKILL, samples());
        List<PredictionResult> found = repository.findByDimension(DimensionType.SKILL);
        assertEquals(1, found.size());
        assertTrue(repository.findByDimension(DimensionType.REGION).isEmpty());
    }

    @Test
    void AC_12_模型输出非法时显式失败不入库() {
        ai.fail = true;
        assertThrows(RuntimeException.class, () -> orchestration.run(DimensionType.SKILL, samples()));
        assertTrue(repository.findAll().isEmpty(), "失败不得写入臆造结果");
    }

    @Test
    void AC_12_数据不足时显式失败不臆造预测() {
        assertThrows(RuntimeException.class,
                () -> orchestration.run(DimensionType.SKILL, Collections.<DemandSample>emptyList()),
                "数据不足不得输出无依据预测");
    }
}
