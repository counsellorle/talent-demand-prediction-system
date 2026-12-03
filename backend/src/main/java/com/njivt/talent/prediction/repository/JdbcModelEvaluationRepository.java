package com.njivt.talent.prediction.repository;

import com.njivt.talent.common.persistence.JdbcSupport;
import com.njivt.talent.prediction.domain.ModelEvaluation;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.util.List;

/**
 * 模型评估 JDBC 仓储（M7 / T-033）。model_code / model_version 为 V10 补齐列，可直接追溯。
 */
public class JdbcModelEvaluationRepository extends JdbcSupport implements ModelEvaluationRepository {

    private final RowMapper<ModelEvaluation> mapper = (rs, rowNum) -> new ModelEvaluation(
            rs.getLong("id"),
            rs.getString("model_code"),
            rs.getString("model_version"),
            rs.getString("period"),
            rs.getString("result_summary"),
            rs.getString("metrics"),
            rs.getObject("evaluated_by") == null ? null : rs.getLong("evaluated_by"),
            date(rs.getTimestamp("evaluated_at")));

    public JdbcModelEvaluationRepository(JdbcTemplate jdbc) {
        super(jdbc);
    }

    @Override
    public ModelEvaluation save(ModelEvaluation evaluation) {
        long modelId = resolveModelId(evaluation.getModelCode(), evaluation.getModelVersion());
        long id = insert("INSERT INTO model_evaluation(model_id, model_code, model_version, period,"
                        + " result_summary, metrics, evaluated_by, evaluated_at) VALUES(?,?,?,?,?,?,?,?)",
                modelId, evaluation.getModelCode(), evaluation.getModelVersion(),
                evaluation.getPeriod(), evaluation.getResultSummary(), evaluation.getMetrics(),
                evaluation.getEvaluatedBy(), ts(evaluation.getEvaluatedAt()));
        return new ModelEvaluation(id, evaluation.getModelCode(), evaluation.getModelVersion(),
                evaluation.getPeriod(), evaluation.getResultSummary(), evaluation.getMetrics(),
                evaluation.getEvaluatedBy(), evaluation.getEvaluatedAt());
    }

    @Override
    public List<ModelEvaluation> findByModel(String modelCode) {
        return jdbc.query("SELECT * FROM model_evaluation WHERE model_code = ? ORDER BY evaluated_at DESC",
                mapper, modelCode);
    }
}
