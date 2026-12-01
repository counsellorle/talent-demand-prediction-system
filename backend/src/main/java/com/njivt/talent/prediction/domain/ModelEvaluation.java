package com.njivt.talent.prediction.domain;

import java.util.Date;

/**
 * 模型评估记录（db-design model_evaluation，REQ-11/AC-16/OPEN-05）。
 * 功能性判据优先：result_summary 可追溯即可，metrics 本版为空（不设数值阈值）。
 */
public class ModelEvaluation {
    private final Long id;
    private final String modelCode;
    private final String modelVersion;
    private final String period;
    private final String resultSummary;
    private final String metrics;
    private final Long evaluatedBy;
    private final Date evaluatedAt;

    public ModelEvaluation(Long id, String modelCode, String modelVersion, String period,
                           String resultSummary, String metrics, Long evaluatedBy, Date evaluatedAt) {
        this.id = id;
        this.modelCode = modelCode;
        this.modelVersion = modelVersion;
        this.period = period;
        this.resultSummary = resultSummary;
        this.metrics = metrics;
        this.evaluatedBy = evaluatedBy;
        this.evaluatedAt = evaluatedAt == null ? new Date() : evaluatedAt;
    }

    public Long getId() { return id; }
    public String getModelCode() { return modelCode; }
    public String getModelVersion() { return modelVersion; }
    public String getPeriod() { return period; }
    public String getResultSummary() { return resultSummary; }
    public String getMetrics() { return metrics; }
    public Long getEvaluatedBy() { return evaluatedBy; }
    public Date getEvaluatedAt() { return evaluatedAt; }
}
