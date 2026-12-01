package com.njivt.talent.prediction.web;

import com.njivt.talent.prediction.domain.DemandSample;
import com.njivt.talent.prediction.domain.DimensionType;

import java.util.ArrayList;
import java.util.List;

/**
 * POST /predictions/run 请求体（T-034）。
 */
public class RunPredictionRequest {
    private String dimension;
    private List<Sample> samples;

    public static class Sample {
        private String period;
        private String dimensionValue;
        private int demand;
        private String sourceChannel;

        public Sample() { }
        public Sample(String period, String dimensionValue, int demand, String sourceChannel) {
            this.period = period;
            this.dimensionValue = dimensionValue;
            this.demand = demand;
            this.sourceChannel = sourceChannel;
        }

        public String getPeriod() { return period; }
        public void setPeriod(String v) { this.period = v; }
        public String getDimensionValue() { return dimensionValue; }
        public void setDimensionValue(String v) { this.dimensionValue = v; }
        public int getDemand() { return demand; }
        public void setDemand(int v) { this.demand = v; }
        public String getSourceChannel() { return sourceChannel; }
        public void setSourceChannel(String v) { this.sourceChannel = v; }
    }

    public String getDimension() { return dimension; }
    public void setDimension(String v) { this.dimension = v; }
    public List<Sample> getSamples() { return samples; }
    public void setSamples(List<Sample> v) { this.samples = v; }

    public DimensionType dimensionType() {
        if (dimension == null || dimension.trim().isEmpty()) {
            throw new IllegalArgumentException("预测维度必填");
        }
        return DimensionType.valueOf(dimension.toUpperCase());
    }

    public List<DemandSample> toSamples() {
        if (samples == null || samples.isEmpty()) {
            throw new IllegalArgumentException("预测输入数据不能为空");
        }
        List<DemandSample> out = new ArrayList<DemandSample>();
        for (Sample s : samples) {
            out.add(new DemandSample(s.getPeriod(), s.getDimensionValue(),
                    s.getDemand(), s.getSourceChannel()));
        }
        return out;
    }
}
