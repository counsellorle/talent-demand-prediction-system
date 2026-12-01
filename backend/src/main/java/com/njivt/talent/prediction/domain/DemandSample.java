package com.njivt.talent.prediction.domain;

import com.njivt.talent.governance.TraceableSource;

import java.util.Date;

/**
 * 确定性统计输入样本：某周期、某维度取值的招聘需求量（REQ-08/09）。
 * 实现 TraceableSource（INV-01）：来源缺失不得进入统计。
 */
public class DemandSample implements TraceableSource {

    private final String period;
    private final String dimensionValue;
    private final int demand;
    private final String sourceChannel;
    private final Date collectedAt;
    private final String sourceRef;

    public DemandSample(String period, String dimensionValue, int demand, String sourceChannel) {
        this(period, dimensionValue, demand, sourceChannel, new Date(),
                sourceChannel + "#" + period);
    }

    public DemandSample(String period, String dimensionValue, int demand,
                        String sourceChannel, Date collectedAt, String sourceRef) {
        if (period == null || period.trim().isEmpty()) {
            throw new IllegalArgumentException("统计周期必填");
        }
        if (dimensionValue == null || dimensionValue.trim().isEmpty()) {
            throw new IllegalArgumentException("维度取值必填");
        }
        if (demand < 0) {
            throw new IllegalArgumentException("需求量不得为负");
        }
        if (sourceChannel == null || sourceChannel.trim().isEmpty()) {
            throw new IllegalArgumentException("来源渠道必填（INV-01）");
        }
        this.period = period;
        this.dimensionValue = dimensionValue;
        this.demand = demand;
        this.sourceChannel = sourceChannel;
        this.collectedAt = collectedAt == null ? new Date() : collectedAt;
        this.sourceRef = (sourceRef == null || sourceRef.trim().isEmpty())
                ? sourceChannel + "#" + period : sourceRef;
    }

    public String getPeriod() { return period; }
    public String getDimensionValue() { return dimensionValue; }
    public int getDemand() { return demand; }

    @Override public String getSourceChannel() { return sourceChannel; }
    @Override public Date getCollectedAt() { return collectedAt; }
    @Override public String getSourceRef() { return sourceRef; }
}
