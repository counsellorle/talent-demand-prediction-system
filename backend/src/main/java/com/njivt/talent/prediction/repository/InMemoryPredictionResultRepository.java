package com.njivt.talent.prediction.repository;

import com.njivt.talent.prediction.domain.DimensionType;
import com.njivt.talent.prediction.domain.PredictionResult;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 内存预测结果库（无 MySQL 环境可验证业务逻辑；后续替换为 MyBatis 实现即可，服务层不变）。
 */
public class InMemoryPredictionResultRepository implements PredictionResultRepository {
    private final Map<Long, PredictionResult> store = new ConcurrentHashMap<Long, PredictionResult>();
    private final AtomicLong seq = new AtomicLong(0);

    @Override
    public PredictionResult save(PredictionResult result) {
        // 内存实现：id 由仓储分配（构造时为 null）
        PredictionResult stored = new PredictionResult(
                seq.incrementAndGet(), result.getModelCode(), result.getModelVersion(),
                result.getDimensionType(), result.getDimensionValue(), result.getPeriod(),
                result.getConclusion(), result.getTrendJson(), result.getRankingJson(),
                result.getWarningLevel(), result.getWarningBasis(),
                result.getSourceChannel(), result.getCollectedAt(), result.getSourceRef(),
                result.getGeneratedAt());
        store.put(stored.getId(), stored);
        return stored;
    }

    @Override
    public List<PredictionResult> findAll() {
        List<PredictionResult> list = new ArrayList<PredictionResult>(store.values());
        Collections.sort(list, new java.util.Comparator<PredictionResult>() {
            @Override public int compare(PredictionResult a, PredictionResult b) {
                return a.getId().compareTo(b.getId());
            }
        });
        return list;
    }

    @Override
    public List<PredictionResult> findByDimension(DimensionType dimensionType) {
        List<PredictionResult> out = new ArrayList<PredictionResult>();
        for (PredictionResult r : findAll()) {
            if (r.getDimensionType() == dimensionType) out.add(r);
        }
        return out;
    }
}
