package com.njivt.talent.prediction.service;

import com.njivt.talent.prediction.domain.DimensionType;
import com.njivt.talent.prediction.domain.WarningResult;

import java.util.ArrayList;
import java.util.List;

/**
 * T-032 / AC-15 / OPEN-07：预警输出与不完整数据拦截（先证后码）。
 * - 未配置阈值：不出具任何预警，reason 显式提示"阈值未配置"；
 * - 数据不完整（growth 为 null 即环比缺失）：跳过并标注原因，不估算、不臆造；
 * - 阈值以 Double 存储，超阈值出预警并按变化方向分级；每次调整写入变更历史（留痕）。
 */
public class WarningService {

    /** 预警候选：技能项 + 环比变化率（null 表示数据不完整） + 来源依据。 */
    public static class WarningCandidate {
        private final String item;
        private final Double growth;
        private final String basis;
        public WarningCandidate(String item, Double growth, String basis) {
            this.item = item;
            this.growth = growth;
            this.basis = basis;
        }
        public String getItem() { return item; }
        public Double getGrowth() { return growth; }
        public String getBasis() { return basis; }
    }

    /** 阈值变更留痕（OPEN-07）。 */
    public static class ThresholdChange {
        private final Double oldValue;
        private final Double newValue;
        public ThresholdChange(Double oldValue, Double newValue) {
            this.oldValue = oldValue;
            this.newValue = newValue;
        }
        public Double getOldValue() { return oldValue; }
        public Double getNewValue() { return newValue; }
    }

    private Double threshold;
    private final List<ThresholdChange> changeHistory = new ArrayList<ThresholdChange>();

    /** 设置预警阈值并留痕（OPEN-07：调整须留痕）。 */
    public void setThreshold(Double threshold) {
        if (threshold == null || threshold < 0) {
            throw new IllegalArgumentException("预警阈值须为非负数");
        }
        changeHistory.add(new ThresholdChange(this.threshold, threshold));
        this.threshold = threshold;
    }

    public Double getThreshold() { return threshold; }
    public List<ThresholdChange> getChangeHistory() { return new ArrayList<ThresholdChange>(changeHistory); }

    /**
     * 依据阈值判定预警。
     */
    public WarningResult evaluate(DimensionType dimensionType, List<WarningCandidate> candidates) {
        if (threshold == null) {
            return new WarningResult(new ArrayList<WarningResult.WarningItem>(),
                    new ArrayList<WarningResult.SkippedItem>(),
                    "预警阈值未配置，依 OPEN-07/AC-15 不出具预警");
        }
        List<WarningResult.WarningItem> warnings = new ArrayList<WarningResult.WarningItem>();
        List<WarningResult.SkippedItem> skipped = new ArrayList<WarningResult.SkippedItem>();
        List<WarningCandidate> safe = candidates == null
                ? new ArrayList<WarningCandidate>() : candidates;

        for (WarningCandidate c : safe) {
            if (c.getGrowth() == null) {
                skipped.add(new WarningResult.SkippedItem(c.getItem(), "数据不完整，环比缺失，不出具预警"));
                continue;
            }
            double g = c.getGrowth();
            if (Math.abs(g) >= threshold) {
                String level = g > 0 ? "上升预警" : "下降预警";
                String basis = String.format("环比%+.1f%%，超阈值%.0f%%；依据=%s",
                        g * 100, threshold * 100, c.getBasis() == null ? "未提供来源" : c.getBasis());
                warnings.add(new WarningResult.WarningItem(c.getItem(), level, g, basis));
            }
        }
        String reason = warnings.isEmpty() ? "无触发预警的技能项" : "按配置阈值判定，共 " + warnings.size() + " 项预警";
        return new WarningResult(warnings, skipped, reason);
    }
}
