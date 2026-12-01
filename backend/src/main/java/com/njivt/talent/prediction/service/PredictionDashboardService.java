package com.njivt.talent.prediction.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.njivt.talent.prediction.domain.DimensionType;
import com.njivt.talent.prediction.domain.PredictionResult;
import com.njivt.talent.prediction.domain.WarningResult;
import com.njivt.talent.prediction.repository.PredictionResultRepository;

import java.util.ArrayList;
import java.util.List;

/**
 * T-035 看板聚合：从预测结果库读取趋势/排行/预警，组装为看板快照 DTO。
 * 无数据时返回 null（由前端显式呈现空态，不以空数组冒充数据，plan.md 11章）。
 */
public class PredictionDashboardService {

    /** 看板快照：与前端 api/prediction.ts 的 PredictionSnapshot 对应。 */
    public static class Snapshot {
        private final double demandIndex;
        private final int jobCount;
        private final int skillCount;
        private final int alertCount;
        private final List<TrendPointDto> trend;
        private final List<RankingDto> ranking;
        private final String conclusion;
        private final String reason;

        public Snapshot(double demandIndex, int jobCount, int skillCount, int alertCount,
                        List<TrendPointDto> trend, List<RankingDto> ranking,
                        String conclusion, String reason) {
            this.demandIndex = demandIndex;
            this.jobCount = jobCount;
            this.skillCount = skillCount;
            this.alertCount = alertCount;
            this.trend = trend;
            this.ranking = ranking;
            this.conclusion = conclusion;
            this.reason = reason;
        }
        public double getDemandIndex() { return demandIndex; }
        public int getJobCount() { return jobCount; }
        public int getSkillCount() { return skillCount; }
        public int getAlertCount() { return alertCount; }
        public List<TrendPointDto> getTrend() { return trend; }
        public List<RankingDto> getRanking() { return ranking; }
        public String getConclusion() { return conclusion; }
        public String getReason() { return reason; }
    }

    public static class TrendPointDto {
        private final String period;
        private final double value;
        public TrendPointDto(String period, double value) { this.period = period; this.value = value; }
        public String getPeriod() { return period; }
        public double getValue() { return value; }
    }

    public static class RankingDto {
        private final String skill;
        private final double heat;
        private final String level;
        public RankingDto(String skill, double heat, String level) {
            this.skill = skill; this.heat = heat; this.level = level;
        }
        public String getSkill() { return skill; }
        public double getHeat() { return heat; }
        public String getLevel() { return level; }
    }

    private final PredictionResultRepository repository;
    private final WarningService warningService;
    private final ObjectMapper mapper;

    public PredictionDashboardService(PredictionResultRepository repository, WarningService warningService) {
        this.repository = repository;
        this.warningService = warningService;
        this.mapper = new ObjectMapper();
    }

    /**
     * 汇总最新预测结果为看板快照。
     *
     * @param dimensionType 维度（null 表示全部）
     * @return 快照；无预测结果时返回 null（前端显式空态）
     */
    public Snapshot snapshot(DimensionType dimensionType) {
        List<PredictionResult> results = dimensionType == null
                ? repository.findAll() : repository.findByDimension(dimensionType);
        if (results.isEmpty()) return null;

        List<TrendPointDto> trend = new ArrayList<TrendPointDto>();
        List<RankingDto> ranking = new ArrayList<RankingDto>();
        int jobCount = 0;
        String conclusion = null;

        for (PredictionResult r : results) {
            if (conclusion == null) conclusion = r.getConclusion();
            trend.addAll(readTrend(r.getTrendJson()));
            ranking.addAll(readRanking(r.getRankingJson()));
            if (r.getDimensionType() == DimensionType.POSITION) jobCount++;
        }

        // 预警按当前配置阈值判定（未配置时 warnings 空、reason 显式）
        List<WarningService.WarningCandidate> candidates = new ArrayList<WarningService.WarningCandidate>();
        for (int i = 1; i < trend.size(); i++) {
            TrendPointDto prev = trend.get(i - 1);
            TrendPointDto curr = trend.get(i);
            Double growth = prev.getValue() == 0 ? 0.0
                    : (curr.getValue() - prev.getValue()) / prev.getValue();
            candidates.add(new WarningService.WarningCandidate(curr.getPeriod(), growth, curr.getPeriod()));
        }
        WarningResult wr = warningService.evaluate(DimensionType.TIME, candidates);

        double demandIndex = 0;
        if (!trend.isEmpty()) {
            double sum = 0;
            for (TrendPointDto p : trend) sum += p.getValue();
            demandIndex = sum / trend.size();
        }
        return new Snapshot(demandIndex, jobCount, ranking.size(), wr.getWarnings().size(),
                trend, ranking, conclusion, wr.getReason());
    }

    private List<TrendPointDto> readTrend(String json) {
        List<TrendPointDto> out = new ArrayList<TrendPointDto>();
        if (json == null || json.trim().isEmpty()) return out;
        try {
            JsonNode arr = mapper.readTree(json);
            if (arr == null || !arr.isArray()) return out;
            for (JsonNode n : arr) {
                String period = n.has("period") ? n.get("period").asText() : "";
                double value = n.has("total") ? n.get("total").asDouble() : 0;
                out.add(new TrendPointDto(period, value));
            }
        } catch (Exception ignored) {
            // 统计 JSON 由系统生成，解析失败时返回空趋势，不臆造
        }
        return out;
    }

    private List<RankingDto> readRanking(String json) {
        List<RankingDto> out = new ArrayList<RankingDto>();
        if (json == null || json.trim().isEmpty()) return out;
        try {
            JsonNode arr = mapper.readTree(json);
            if (arr == null || !arr.isArray()) return out;
            for (JsonNode n : arr) {
                String item = n.has("item") ? n.get("item").asText() : "";
                double total = n.has("total") ? n.get("total").asDouble() : 0;
                out.add(new RankingDto(item, total, total >= 100 ? "高" : (total >= 50 ? "中" : "低")));
            }
        } catch (Exception ignored) {
        }
        return out;
    }
}
