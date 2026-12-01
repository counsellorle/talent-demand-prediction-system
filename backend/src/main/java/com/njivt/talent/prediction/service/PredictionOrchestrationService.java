package com.njivt.talent.prediction.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.njivt.talent.prediction.domain.DemandSample;
import com.njivt.talent.prediction.domain.DimensionType;
import com.njivt.talent.prediction.domain.PredictionResult;
import com.njivt.talent.prediction.repository.PredictionResultRepository;
import com.njivt.talent.prediction.statistics.DeterministicStatistics;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * T-030 / AC-12 / AC-14：预测编排（ADR-02 模块内 Bean 调用 ai 门面）。
 * 编排链路：确定性统计 → 大模型解读 → 结构化校验 → 写入预测结果库。
 * - 数值计算由 DeterministicStatistics 完成，大模型只做解读，不臆造数值（ADR-03）；
 * - 数据不足 / 模型输出非法时显式失败，不入库不臆造（失败显式）。
 */
public class PredictionOrchestrationService {

    private static final Logger log = LoggerFactory.getLogger(PredictionOrchestrationService.class);
    private static final String MODEL_CODE = "DEFAULT_TREND_MODEL";
    private static final String MODEL_VERSION = "v1";

    /** AI 解读门面：由 ai 模块适配实现（Bean 调用，不跨服务 HTTP）。 */
    public interface AiInterpreter {
        String interpret(String dimension, String statisticsJson);
    }

    private final AiInterpreter ai;
    private final PredictionResultRepository repository;
    private final DeterministicStatistics statistics;
    private final ObjectMapper mapper;

    public PredictionOrchestrationService(AiInterpreter ai, PredictionResultRepository repository) {
        this.ai = ai;
        this.repository = repository;
        this.statistics = new DeterministicStatistics();
        this.mapper = new ObjectMapper();
    }

    /**
     * 运行一次预测并入库。
     *
     * @return 已入库的预测结果
     * @throws IllegalStateException 数据不足或模型输出非法
     */
    public PredictionResult run(DimensionType dimensionType, List<DemandSample> samples) {
        if (samples == null || samples.isEmpty()) {
            throw new IllegalStateException("预测输入数据不足，不出具无依据预测（SCN-05）");
        }

        // 1. 确定性统计
        DeterministicStatistics.AnalysisResult analysis = statistics.analyze(dimensionType, samples);
        if (analysis.getConfidence() == DeterministicStatistics.Confidence.LOW
                && analysis.getTrend().isEmpty()) {
            throw new IllegalStateException("统计数据不足，无法运行预测");
        }

        // 2. 大模型解读（模块内 Bean 调用）
        String statsJson = toJson(analysis);
        String rawInterpretation = ai.interpret(dimensionType.name(), statsJson);

        // 3. 结构化校验：必需结论字段存在，失败显式
        String conclusion;
        try {
            JsonNode node = mapper.readTree(rawInterpretation);
            if (node == null || !node.has("conclusion") || node.get("conclusion").isNull()) {
                throw new IllegalStateException("模型输出缺少必需字段 conclusion");
            }
            conclusion = node.get("conclusion").asText();
        } catch (Exception e) {
            throw new IllegalStateException("预测结果结构化校验失败: " + e.getMessage(), e);
        }

        // 4. 溯源取自输入样本（INV-01），写入预测结果库
        DemandSample first = samples.get(0);
        String trendJson = toJson(analysis.getTrend());
        String rankingJson = toJson(analysis.getRanking());
        PredictionResult result = new PredictionResult(
                null, MODEL_CODE, MODEL_VERSION, dimensionType,
                first.getDimensionValue(), first.getPeriod(), conclusion,
                trendJson, rankingJson,
                null, null, // 预警由 WarningService 单独判定后填充（T-032）
                first.getSourceChannel(), first.getCollectedAt(), first.getSourceRef(),
                new Date());
        PredictionResult saved = repository.save(result);
        log.info("prediction completed: dimension={}, samples={}, resultId={}",
                dimensionType, samples.size(), saved.getId());
        return saved;
    }

    private String toJson(Object obj) {
        try {
            return mapper.writeValueAsString(obj);
        } catch (Exception e) {
            throw new IllegalStateException("统计结果序列化失败", e);
        }
    }
}
