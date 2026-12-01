package com.njivt.talent.prediction.repository;

import com.njivt.talent.prediction.domain.ModelEvaluation;

import java.util.List;

/**
 * 模型评估记录仓储（T-033）。
 */
public interface ModelEvaluationRepository {
    ModelEvaluation save(ModelEvaluation evaluation);
    List<ModelEvaluation> findByModel(String modelCode);
}
