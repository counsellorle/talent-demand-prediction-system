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
        String conclusion = null;

        for (PredictionResult r : results) {
            if (conclusion == null) conclusion = r.getConclusion();
            trend.addAll(readTrend(r.getTrendJson()));
            ranking.addAll(readRanking(r.getRankingJson()));
        }

        // 覆盖岗位数取 POSITION 维度结果的去重取值数：看板切到技能/区域时也应显示岗位覆盖，
        // 不能因为当前查询过滤了维度就恒为 0。
        int jobCount = countDistinctPositionValues();

        // 同一维度可能有多批次预测结果，直接在快照里拼接会导致同一 period 重复、排行重复计数，
        // 看板曲线/预警因此失真；统一按 period/条目取均值合并（与前端聚合口径一致）。
        trend = mergeTrend(trend);
        ranking = mergeRanking(ranking);

        // 预警按当前配置阈值判定（未配置时 warnings 空、reason 显式）
        List<WarningService.WarningCandidate> candidates = warningCandidates(trend);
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

    /** POSITION 维度去重取值数（岗位覆盖口径），无岗位预测时为 0。 */
    private int countDistinctPositionValues() {
        java.util.Set<String> values = new java.util.HashSet<String>();
        for (PredictionResult r : repository.findByDimension(DimensionType.POSITION)) {
            String v = r.getDimensionValue();
            values.add(v == null || v.trim().isEmpty() ? String.valueOf(r.getId()) : v.trim());
        }
        return values.size();
    }

    /**
     * 预警候选：基于合并后的趋势逐期计算环比，period 作可追溯依据。
     * 预警接口也复用此方法，避免"阈值已配置但候选恒为空"导致永远无预警。
     */
    public List<WarningService.WarningCandidate> warningCandidates(List<TrendPointDto> trend) {
        List<WarningService.WarningCandidate> candidates = new ArrayList<WarningService.WarningCandidate>();
        if (trend == null) return candidates;
        for (int i = 1; i < trend.size(); i++) {
            TrendPointDto prev = trend.get(i - 1);
            TrendPointDto curr = trend.get(i);
            Double growth = prev.getValue() == 0 ? 0.0
                    : (curr.getValue() - prev.getValue()) / prev.getValue();
            candidates.add(new WarningService.WarningCandidate(curr.getPeriod(), growth, curr.getPeriod()));
        }
        return candidates;
    }

    /** 按 period 取均值合并（同 period 来自多批次预测结果时，不累加）。 */
    private List<TrendPointDto> mergeTrend(List<TrendPointDto> raw) {
        java.util.Map<String, double[]> agg = new java.util.TreeMap<String, double[]>();
        for (TrendPointDto p : raw) {
            if (p == null || p.getPeriod() == null) continue;
            double[] v = agg.get(p.getPeriod());
            if (v == null) { v = new double[]{0, 0}; agg.put(p.getPeriod(), v); }
            v[0] += p.getValue();
            v[1] += 1;
        }
        List<TrendPointDto> out = new ArrayList<TrendPointDto>();
        for (java.util.Map.Entry<String, double[]> e : agg.entrySet()) {
            out.add(new TrendPointDto(e.getKey(), round(e.getValue()[0] / e.getValue()[1])));
        }
        return out;
    }

    /** 按条目取均值合并，并按热度降序，等级按均值重新判定（不因重复批次虚高）。 */
    private List<RankingDto> mergeRanking(List<RankingDto> raw) {
        java.util.Map<String, double[]> agg = new java.util.LinkedHashMap<String, double[]>();
        for (RankingDto r : raw) {
            if (r == null || r.getSkill() == null) continue;
            double[] v = agg.get(r.getSkill());
            if (v == null) { v = new double[]{0, 0}; agg.put(r.getSkill(), v); }
            v[0] += r.getHeat();
            v[1] += 1;
        }
        List<RankingDto> out = new ArrayList<RankingDto>();
        for (java.util.Map.Entry<String, double[]> e : agg.entrySet()) {
            double heat = round(e.getValue()[0] / e.getValue()[1]);
            out.add(new RankingDto(e.getKey(), heat, levelOf(heat)));
        }
        java.util.Collections.sort(out, new java.util.Comparator<RankingDto>() {
            @Override public int compare(RankingDto a, RankingDto b) {
                return Double.compare(b.getHeat(), a.getHeat());
            }
        });
        return out;
    }

    private String levelOf(double heat) {
        return heat >= 100 ? "高" : (heat >= 50 ? "中" : "低");
    }

    private double round(double v) {
        return Math.round(v * 100d) / 100d;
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
