package com.njivt.talent.prediction.statistics;

import com.njivt.talent.prediction.domain.DemandSample;
import com.njivt.talent.prediction.domain.DimensionType;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * T-029 / AC-13：确定性统计计算（ADR-03）。
 * 时序求和、环比增长率、排行等数值计算全部在后端 Java 实现，不依赖大模型。
 * 数据稀疏时显式标注可信度限制，不以稀疏样本冒充确定性趋势结论（SCN-04/05 异常场景）。
 */
public class DeterministicStatistics {

    public enum Confidence { HIGH, MEDIUM, LOW }

    /** 趋势点：周期 + 该周期需求量合计 + 环比增长率（首周期为 0）。 */
    public static class TrendPoint {
        private final String period;
        private final int total;
        private final double momGrowth;

        public TrendPoint(String period, int total, double momGrowth) {
            this.period = period;
            this.total = total;
            this.momGrowth = momGrowth;
        }
        public String getPeriod() { return period; }
        public int getTotal() { return total; }
        public double getMomGrowth() { return momGrowth; }
    }

    /** 排行项：维度取值 + 需求量合计。 */
    public static class RankingItem {
        private final String item;
        private final int total;
        public RankingItem(String item, int total) { this.item = item; this.total = total; }
        public String getItem() { return item; }
        public int getTotal() { return total; }
    }

    /** 分析结果：趋势 + 排行 + 可信度 + 限制说明。 */
    public static class AnalysisResult {
        private final DimensionType dimensionType;
        private final List<TrendPoint> trend;
        private final List<RankingItem> ranking;
        private final Confidence confidence;
        private final List<String> limitations;

        public AnalysisResult(DimensionType dimensionType, List<TrendPoint> trend,
                              List<RankingItem> ranking, Confidence confidence, List<String> limitations) {
            this.dimensionType = dimensionType;
            this.trend = trend;
            this.ranking = ranking;
            this.confidence = confidence;
            this.limitations = limitations;
        }
        public DimensionType getDimensionType() { return dimensionType; }
        public List<TrendPoint> getTrend() { return trend; }
        public List<RankingItem> getRanking() { return ranking; }
        public Confidence getConfidence() { return confidence; }
        public List<String> getLimitations() { return limitations; }
    }

    /**
     * 按维度做确定性统计：
     * - 趋势：按周期升序汇总各周期需求量，逐周期算环比 (curr-prev)/prev；
     * - 排行：按维度取值汇总需求量，降序排列；
     * - 可信度：周期数≥3 为 HIGH，=2 为 MEDIUM，≤1 或空为 LOW。
     */
    public AnalysisResult analyze(DimensionType dimensionType, List<DemandSample> samples) {
        if (dimensionType == null) {
            throw new IllegalArgumentException("分析维度必填");
        }
        List<DemandSample> safe = samples == null ? Collections.<DemandSample>emptyList() : samples;

        // 1. 按周期汇总（LinkedHashMap 保留插入顺序，随后按 key 排序）
        Map<String, Integer> byPeriod = new LinkedHashMap<String, Integer>();
        for (DemandSample s : safe) {
            Integer old = byPeriod.get(s.getPeriod());
            byPeriod.put(s.getPeriod(), (old == null ? 0 : old) + s.getDemand());
        }
        List<String> periods = new ArrayList<String>(byPeriod.keySet());
        Collections.sort(periods);

        List<TrendPoint> trend = new ArrayList<TrendPoint>();
        int prev = -1;
        for (String p : periods) {
            int total = byPeriod.get(p);
            double growth = prev < 0 ? 0.0 : (prev == 0 ? 0.0 : (double) (total - prev) / prev);
            trend.add(new TrendPoint(p, total, growth));
            prev = total;
        }

        // 2. 按维度取值汇总 + 降序排行
        Map<String, Integer> byValue = new LinkedHashMap<String, Integer>();
        for (DemandSample s : safe) {
            Integer old = byValue.get(s.getDimensionValue());
            byValue.put(s.getDimensionValue(), (old == null ? 0 : old) + s.getDemand());
        }
        List<RankingItem> ranking = new ArrayList<RankingItem>();
        for (Map.Entry<String, Integer> e : byValue.entrySet()) {
            ranking.add(new RankingItem(e.getKey(), e.getValue()));
        }
        Collections.sort(ranking, new java.util.Comparator<RankingItem>() {
            @Override public int compare(RankingItem a, RankingItem b) {
                int c = Integer.compare(b.getTotal(), a.getTotal());
                return c != 0 ? c : a.getItem().compareTo(b.getItem());
            }
        });

        // 3. 可信度与限制
        Confidence confidence;
        List<String> limitations = new ArrayList<String>();
        int periodCount = periods.size();
        if (periodCount >= 3) {
            confidence = Confidence.HIGH;
        } else if (periodCount == 2) {
            confidence = Confidence.MEDIUM;
            limitations.add("仅两个周期，趋势判断可信度有限");
        } else {
            confidence = Confidence.LOW;
            limitations.add(periodCount == 0 ? "无匹配数据，不输出趋势结论" : "仅单个周期，不足以判定趋势");
        }
        return new AnalysisResult(dimensionType, trend, ranking, confidence, limitations);
    }
}
