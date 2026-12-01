package com.njivt.talent.prediction.domain;

import java.util.List;

/**
 * 预警判定输出（T-032 / AC-15）。
 * warnings 为空时 reason 显式说明原因；数据不完整项进 skipped，不估算（INV-11）。
 */
public class WarningResult {
    public static class WarningItem {
        private final String item;
        private final String level;
        private final double growth;
        private final String basis;

        public WarningItem(String item, String level, double growth, String basis) {
            this.item = item;
            this.level = level;
            this.growth = growth;
            this.basis = basis;
        }
        public String getItem() { return item; }
        public String getLevel() { return level; }
        public double getGrowth() { return growth; }
        public String getBasis() { return basis; }
    }

    public static class SkippedItem {
        private final String item;
        private final String reason;
        public SkippedItem(String item, String reason) { this.item = item; this.reason = reason; }
        public String getItem() { return item; }
        public String getReason() { return reason; }
    }

    private final List<WarningItem> warnings;
    private final List<SkippedItem> skipped;
    private final String reason;

    public WarningResult(List<WarningItem> warnings, List<SkippedItem> skipped, String reason) {
        this.warnings = warnings;
        this.skipped = skipped;
        this.reason = reason;
    }

    public List<WarningItem> getWarnings() { return warnings; }
    public List<SkippedItem> getSkipped() { return skipped; }
    public String getReason() { return reason; }
}
