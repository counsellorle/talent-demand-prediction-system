package com.njivt.talent.prediction.service;

import com.njivt.talent.prediction.domain.ModelEvaluation;
import com.njivt.talent.prediction.repository.InMemoryModelEvaluationRepository;
import com.njivt.talent.prediction.repository.ModelEvaluationRepository;

import java.util.List;

/**
 * T-033 / AC-16 / OPEN-05：模型评估记录。
 * 功能性判据优先，不设数值阈值；metrics 本版为空。模型切换后须重新评测
 * （hasEvaluation 按 modelCode+version 判断，旧版本结论不冒充新版本）。
 */
public class ModelEvaluationService {

    private final ModelEvaluationRepository repository;

    public ModelEvaluationService(ModelEvaluationRepository repository) {
        this.repository = repository;
    }

    public ModelEvaluationService() {
        this(new InMemoryModelEvaluationRepository());
    }

    public ModelEvaluation record(String modelCode, String modelVersion, String period,
                                  String resultSummary, Long evaluatedBy) {
        if (modelCode == null || modelCode.trim().isEmpty()) {
            throw new IllegalArgumentException("模型编码必填");
        }
        if (resultSummary == null || resultSummary.trim().isEmpty()) {
            throw new IllegalArgumentException("评估结论不得为空（不得冒充评估完成）");
        }
        // OPEN-05：本版不写数值指标，metrics 保持 null
        return repository.save(new ModelEvaluation(null, modelCode, modelVersion, period,
                resultSummary, null, evaluatedBy, new java.util.Date()));
    }

    public List<ModelEvaluation> findByModel(String modelCode) {
        return repository.findByModel(modelCode);
    }

    public boolean hasEvaluation(String modelCode, String modelVersion) {
        for (ModelEvaluation e : repository.findByModel(modelCode)) {
            if (modelVersion != null && modelVersion.equals(e.getModelVersion())) return true;
        }
        return false;
    }
}
