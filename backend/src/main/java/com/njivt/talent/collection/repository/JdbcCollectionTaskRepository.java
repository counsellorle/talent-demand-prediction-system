package com.njivt.talent.collection.repository;

import com.njivt.talent.collection.domain.CollectionTask;
import com.njivt.talent.collection.domain.CollectionTaskMode;
import com.njivt.talent.common.persistence.JdbcSupport;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.util.List;
import java.util.Optional;

/**
 * 采集任务 JDBC 仓储（M7 / T-013）。
 * V10 补齐 source_type / legal_basis / source_config / last_run_summary 四列，与领域字段一一对应。
 */
public class JdbcCollectionTaskRepository extends JdbcSupport implements CollectionTaskRepository {

    private final RowMapper<CollectionTask> mapper = (rs, rowNum) -> {
        CollectionTask task = new CollectionTask();
        task.setId(rs.getLong("id"));
        task.setTaskName(rs.getString("task_name"));
        task.setSourceId(rs.getLong("source_id"));
        task.setMode(CollectionTaskMode.valueOf(rs.getString("mode")));
        task.setCronExpr(rs.getString("cron_expr"));
        task.setStatus(rs.getString("status"));
        task.setLastRunAt(date(rs.getTimestamp("last_run_at")));
        task.setSourceType(rs.getString("source_type"));
        task.setLegalBasis(rs.getString("legal_basis"));
        task.setSourceConfig(rs.getString("source_config"));
        task.setLastRunSummary(rs.getString("last_run_summary"));
        task.setCreatedBy(rs.getObject("created_by") == null ? null : rs.getLong("created_by"));
        task.setCreatedAt(date(rs.getTimestamp("created_at")));
        task.setUpdatedAt(date(rs.getTimestamp("updated_at")));
        return task;
    };

    public JdbcCollectionTaskRepository(JdbcTemplate jdbc) {
        super(jdbc);
    }

    @Override
    public CollectionTask save(CollectionTask task) {
        if (task.getId() == null) {
            long id = insert("INSERT INTO collection_task(task_name, source_id, mode, cron_expr, source_type,"
                            + " legal_basis, source_config, status, last_run_at, last_run_summary, created_by)"
                            + " VALUES(?,?,?,?,?,?,?,?,?,?,?)",
                    task.getTaskName(), task.getSourceId(), task.getMode().name(), task.getCronExpr(),
                    task.getSourceType(), task.getLegalBasis(), task.getSourceConfig(),
                    task.getStatus(), ts(task.getLastRunAt()), task.getLastRunSummary(),
                    task.getCreatedBy() == null ? 0L : task.getCreatedBy());
            task.setId(id);
            return task;
        }
        update("UPDATE collection_task SET task_name = ?, source_id = ?, mode = ?, cron_expr = ?,"
                        + " source_type = ?, legal_basis = ?, source_config = ?, status = ?,"
                        + " last_run_at = ?, last_run_summary = ? WHERE id = ?",
                task.getTaskName(), task.getSourceId(), task.getMode().name(), task.getCronExpr(),
                task.getSourceType(), task.getLegalBasis(), task.getSourceConfig(),
                task.getStatus(), ts(task.getLastRunAt()), task.getLastRunSummary(), task.getId());
        return task;
    }

    @Override
    public Optional<CollectionTask> findById(Long id) {
        if (id == null) {
            return Optional.empty();
        }
        List<CollectionTask> list = jdbc.query("SELECT * FROM collection_task WHERE id = ?", mapper, id);
        return list.isEmpty() ? Optional.<CollectionTask>empty() : Optional.of(list.get(0));
    }

    @Override
    public List<CollectionTask> findAll() {
        return jdbc.query("SELECT * FROM collection_task ORDER BY id DESC", mapper);
    }
}
