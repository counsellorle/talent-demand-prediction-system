package com.njivt.talent.prediction.repository;

import com.njivt.talent.prediction.domain.DimensionType;
import com.njivt.talent.prediction.domain.PredictionResult;

import java.util.List;

/**
 * 预测结果库仓储（T-031）：T-031 预测结果入库、T-035 看板查询。
 */
public interface PredictionResultRepository {
    PredictionResult save(PredictionResult result);
    List<PredictionResult> findAll();
    List<PredictionResult> findByDimension(DimensionType dimensionType);
}
