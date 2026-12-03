package com.njivt.talent.prediction.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.njivt.talent.ai.gateway.LlmGateway;
import com.njivt.talent.common.log.TraceContext;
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
        //    外部网关不可达/超时属「依赖不可用」，按 ADR-03（数值由确定性统计负责、模型只做解读）
        //    降级为确定性结论并显式标注；模型输出非法（缺 conclusion）仍显式失败，不臆造。
        String statsJson = toJson(analysis);
        String rawInterpretation;
        try {
            rawInterpretation = ai.interpret(dimensionType.name(), statsJson);
        } catch (LlmGateway.AiGatewayException e) {
            log.warn("大模型网关不可达，降级为确定性统计结论 [traceId={}]: {}",
                    TraceContext.get(), e.getMessage());
            rawInterpretation = degradedConclusion(analysis);
        }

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

    /**
     * 降级结论：仅用确定性统计已算出的真实数值组织文字，显式标注来源，
     * 不引入任何未经计算的推断（ADR-03 / 失败显式）。
     */
    private String degradedConclusion(DeterministicStatistics.AnalysisResult analysis) {
        StringBuilder text = new StringBuilder("基于确定性统计：");
        List<DeterministicStatistics.TrendPoint> trend = analysis.getTrend();
        if (!trend.isEmpty()) {
            DeterministicStatistics.TrendPoint first = trend.get(0);
            DeterministicStatistics.TrendPoint last = trend.get(trend.size() - 1);
            text.append(first.getPeriod()).append(" 至 ").append(last.getPeriod())
                    .append(" 需求总量由 ").append(first.getTotal())
                    .append(" 变为 ").append(last.getTotal());
            if (trend.size() > 1) {
                text.append("，最新环比 ")
                        .append(String.format(java.util.Locale.ROOT, "%+.1f%%", last.getMomGrowth() * 100));
            }
            text.append("；");
        }
        List<DeterministicStatistics.RankingItem> ranking = analysis.getRanking();
        if (!ranking.isEmpty()) {
            DeterministicStatistics.RankingItem top = ranking.get(0);
            text.append("需求最高为 ").append(top.getItem())
                    .append("（").append(top.getTotal()).append("）；");
        }
        if (!analysis.getLimitations().isEmpty()) {
            text.append("限制：").append(String.join("；", analysis.getLimitations())).append("；");
        }
        text.append("结论由确定性统计算法生成（大模型解读暂不可用）。");

        java.util.Map<String, Object> payload = new java.util.LinkedHashMap<String, Object>();
        payload.put("conclusion", text.toString());
        payload.put("degraded", Boolean.TRUE);
        return toJson(payload);
    }

    private String toJson(Object obj) {
        try {
            return mapper.writeValueAsString(obj);
        } catch (Exception e) {
            throw new IllegalStateException("统计结果序列化失败", e);
        }
    }
}
