package com.njivt.talent.prediction.repository;

import com.njivt.talent.common.persistence.JdbcSupport;
import com.njivt.talent.prediction.domain.DimensionType;
import com.njivt.talent.prediction.domain.PredictionResult;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.util.List;

/**
 * 预测结果 JDBC 仓储（M7 / T-031）。
 * 表 prediction_result：trend 为 TEXT，ranking 为 JSON，conclusion 为 V10 补齐列。
 * 溯源三字段（source_channel/collected_at/source_ref）由领域构造强制非空（INV-01）。
 */
public class JdbcPredictionResultRepository extends JdbcSupport implements PredictionResultRepository {

    private final RowMapper<PredictionResult> mapper = (rs, rowNum) -> new PredictionResult(
            rs.getLong("id"),
            codeOf(rs.getLong("model_id")),
            rs.getString("model_version"),
            DimensionType.valueOf(rs.getString("dimension_type")),
            rs.getString("dimension_value"),
            rs.getString("period"),
            rs.getString("conclusion"),
            rs.getString("trend"),
            rs.getString("ranking"),
            rs.getString("warning_level"),
            rs.getString("warning_basis"),
            rs.getString("source_channel"),
            date(rs.getTimestamp("collected_at")),
            rs.getString("source_ref"),
            date(rs.getTimestamp("generated_at")));

    public JdbcPredictionResultRepository(JdbcTemplate jdbc) {
        super(jdbc);
    }

    @Override
    public PredictionResult save(PredictionResult result) {
        long modelId = resolveModelId(result.getModelCode(), result.getModelVersion());
        long id = insert("INSERT INTO prediction_result(model_id, model_version, dimension_type, dimension_value,"
                        + " period, conclusion, trend, ranking, warning_level, warning_basis,"
                        + " source_channel, collected_at, source_ref, generated_at)"
                        + " VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                modelId, result.getModelVersion(), result.getDimensionType().name(),
                result.getDimensionValue(), result.getPeriod(), result.getConclusion(),
                result.getTrendJson(), result.getRankingJson(),
                result.getWarningLevel(), result.getWarningBasis(),
                result.getSourceChannel(), ts(result.getCollectedAt()), result.getSourceRef(),
                ts(result.getGeneratedAt()));
        return new PredictionResult(id, result.getModelCode(), result.getModelVersion(),
                result.getDimensionType(), result.getDimensionValue(), result.getPeriod(),
                result.getConclusion(), result.getTrendJson(), result.getRankingJson(),
                result.getWarningLevel(), result.getWarningBasis(), result.getSourceChannel(),
                result.getCollectedAt(), result.getSourceRef(), result.getGeneratedAt());
    }

    @Override
    public List<PredictionResult> findAll() {
        return jdbc.query("SELECT * FROM prediction_result ORDER BY generated_at DESC, id DESC", mapper);
    }

    @Override
    public List<PredictionResult> findByDimension(DimensionType dimensionType) {
        return jdbc.query("SELECT * FROM prediction_result WHERE dimension_type = ?"
                + " ORDER BY generated_at DESC, id DESC", mapper, dimensionType.name());
    }

    private String codeOf(long modelId) {
        List<String> codes = jdbc.queryForList(
                "SELECT model_code FROM prediction_model WHERE id = ?", String.class, modelId);
        return codes.isEmpty() ? null : codes.get(0);
    }
}
