package com.njivt.talent.prediction;

import com.njivt.talent.prediction.domain.ModelEvaluation;
import com.njivt.talent.prediction.repository.InMemoryModelEvaluationRepository;
import com.njivt.talent.prediction.repository.ModelEvaluationRepository;
import com.njivt.talent.prediction.service.ModelEvaluationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * T-033 / AC-16 / OPEN-05：模型评估记录可形成，功能性判据优先，不设数值阈值；
 * 模型切换后须重新评测（版本变化时旧评估不可冒充新版本）。
 */
class ModelEvaluationTest {

    private ModelEvaluationService service;
    private ModelEvaluationRepository repository;

    @BeforeEach
    void setUp() {
        repository = new InMemoryModelEvaluationRepository();
        service = new ModelEvaluationService(repository);
    }

    @Test
    void AC_16_评估记录可形成并可查询() {
        ModelEvaluation ev = service.record("DEFAULT_TREND_MODEL", "v1", "2026-02",
                "模型可运行、结果可追溯", 1L);
        assertNotNull(ev);
        assertNotNull(ev.getEvaluatedAt());
        List<ModelEvaluation> found = service.findByModel("DEFAULT_TREND_MODEL");
        assertEquals(1, found.size());
        assertTrue(found.get(0).getResultSummary().contains("可追溯"));
    }

    @Test
    void AC_16_不设数值阈值metrics为空() {
        ModelEvaluation ev = service.record("DEFAULT_TREND_MODEL", "v1", "2026-02", "功能性判据", null);
        assertNull(ev.getMetrics(), "OPEN-05：本版不写数值阈值");
    }

    @Test
    void AC_16_模型版本切换后须重新评测() {
        service.record("DEFAULT_TREND_MODEL", "v1", "2026-02", "v1评估", null);
        assertFalse(service.hasEvaluation("DEFAULT_TREND_MODEL", "v2"),
                "v2 未评测，不得沿用 v1 结论");
        service.record("DEFAULT_TREND_MODEL", "v2", "2026-03", "v2评估", null);
        assertTrue(service.hasEvaluation("DEFAULT_TREND_MODEL", "v2"));
    }
}
