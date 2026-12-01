package com.njivt.talent.prediction.repository;

import com.njivt.talent.prediction.domain.ModelEvaluation;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/** 内存模型评估仓储。 */
public class InMemoryModelEvaluationRepository implements ModelEvaluationRepository {
    private final Map<Long, ModelEvaluation> store = new ConcurrentHashMap<Long, ModelEvaluation>();
    private final AtomicLong seq = new AtomicLong(0);

    @Override
    public ModelEvaluation save(ModelEvaluation evaluation) {
        ModelEvaluation stored = new ModelEvaluation(seq.incrementAndGet(),
                evaluation.getModelCode(), evaluation.getModelVersion(), evaluation.getPeriod(),
                evaluation.getResultSummary(), evaluation.getMetrics(), evaluation.getEvaluatedBy(),
                evaluation.getEvaluatedAt());
        store.put(stored.getId(), stored);
        return stored;
    }

    @Override
    public List<ModelEvaluation> findByModel(String modelCode) {
        List<ModelEvaluation> out = new ArrayList<ModelEvaluation>();
        for (ModelEvaluation e : store.values()) {
            if (modelCode.equals(e.getModelCode())) out.add(e);
        }
        return out;
    }
}
