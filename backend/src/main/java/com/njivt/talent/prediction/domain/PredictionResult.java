package com.njivt.talent.prediction.domain;

import com.njivt.talent.governance.TraceableSource;

import java.util.Date;

/**
 * 预测结果（db-design prediction_result）：趋势/排行/预警，带模型版本与生成时间。
 * 实现 TraceableSource（INV-01）：入库前须具备溯源三字段。
 */
public class PredictionResult implements TraceableSource {
    private final Long id;
    private final String modelCode;
    private final String modelVersion;
    private final DimensionType dimensionType;
    private final String dimensionValue;
    private final String period;
    private final String conclusion;
    private final String trendJson;
    private final String rankingJson;
    private final String warningLevel;
    private final String warningBasis;
    private final String sourceChannel;
    private final Date collectedAt;
    private final String sourceRef;
    private final Date generatedAt;

    public PredictionResult(Long id, String modelCode, String modelVersion,
                            DimensionType dimensionType, String dimensionValue, String period,
                            String conclusion, String trendJson, String rankingJson,
                            String warningLevel, String warningBasis,
                            String sourceChannel, Date collectedAt, String sourceRef, Date generatedAt) {
        if (sourceChannel == null || sourceChannel.trim().isEmpty()
                || collectedAt == null || sourceRef == null || sourceRef.trim().isEmpty()) {
            throw new IllegalArgumentException("预测结果溯源三字段缺失（INV-01）");
        }
        this.id = id;
        this.modelCode = modelCode;
        this.modelVersion = modelVersion;
        this.dimensionType = dimensionType;
        this.dimensionValue = dimensionValue;
        this.period = period;
        this.conclusion = conclusion;
        this.trendJson = trendJson;
        this.rankingJson = rankingJson;
        this.warningLevel = warningLevel;
        this.warningBasis = warningBasis;
        this.sourceChannel = sourceChannel;
        this.collectedAt = collectedAt;
        this.sourceRef = sourceRef;
        this.generatedAt = generatedAt == null ? new Date() : generatedAt;
    }

    public Long getId() { return id; }
    public String getModelCode() { return modelCode; }
    public String getModelVersion() { return modelVersion; }
    public DimensionType getDimensionType() { return dimensionType; }
    public String getDimensionValue() { return dimensionValue; }
    public String getPeriod() { return period; }
    public String getConclusion() { return conclusion; }
    public String getTrendJson() { return trendJson; }
    public String getRankingJson() { return rankingJson; }
    public String getWarningLevel() { return warningLevel; }
    public String getWarningBasis() { return warningBasis; }
    @Override public String getSourceChannel() { return sourceChannel; }
    @Override public Date getCollectedAt() { return collectedAt; }
    @Override public String getSourceRef() { return sourceRef; }
    public Date getGeneratedAt() { return generatedAt; }
}
