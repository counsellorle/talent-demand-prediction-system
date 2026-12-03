package com.njivt.talent.collection.repository;

import com.njivt.talent.collection.domain.CollectionRun;
import com.njivt.talent.common.persistence.JdbcSupport;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.util.List;

/**
 * 采集执行记录 JDBC 仓储（M7）。表 collection_run 由 V10 建立。
 */
public class JdbcCollectionRunRepository extends JdbcSupport implements CollectionRunRepository {

    private final RowMapper<CollectionRun> mapper = (rs, rowNum) -> {
        CollectionRun run = new CollectionRun();
        run.setId(rs.getLong("id"));
        run.setTaskId(rs.getLong("task_id"));
        run.setSourceId(rs.getObject("source_id") == null ? null : rs.getLong("source_id"));
        run.setAdapter(rs.getString("adapter"));
        run.setStatus(rs.getString("status"));
        run.setStartedAt(date(rs.getTimestamp("started_at")));
        run.setFinishedAt(date(rs.getTimestamp("finished_at")));
        run.setFetchedCount(rs.getInt("fetched_count"));
        run.setInsertedCount(rs.getInt("inserted_count"));
        run.setDuplicateCount(rs.getInt("duplicate_count"));
        run.setRejectedCount(rs.getInt("rejected_count"));
        run.setEntityCount(rs.getInt("entity_count"));
        run.setPositionCount(rs.getInt("position_count"));
        run.setErrorMessage(rs.getString("error_message"));
        run.setSourceRef(rs.getString("source_ref"));
        run.setTriggeredBy(rs.getObject("triggered_by") == null ? null : rs.getLong("triggered_by"));
        return run;
    };

    public JdbcCollectionRunRepository(JdbcTemplate jdbc) {
        super(jdbc);
    }

    @Override
    public CollectionRun save(CollectionRun run) {
        if (run.getId() == null) {
            long id = insert("INSERT INTO collection_run(task_id, source_id, adapter, status, started_at,"
                            + " finished_at, fetched_count, inserted_count, duplicate_count, rejected_count,"
                            + " entity_count, position_count, error_message, source_ref, triggered_by)"
                            + " VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                    run.getTaskId(), run.getSourceId(), run.getAdapter(), run.getStatus(),
                    ts(run.getStartedAt()), ts(run.getFinishedAt()), run.getFetchedCount(),
                    run.getInsertedCount(), run.getDuplicateCount(), run.getRejectedCount(),
                    run.getEntityCount(), run.getPositionCount(), run.getErrorMessage(),
                    run.getSourceRef(), run.getTriggeredBy());
            run.setId(id);
            return run;
        }
        update("UPDATE collection_run SET status = ?, finished_at = ?, fetched_count = ?, inserted_count = ?,"
                        + " duplicate_count = ?, rejected_count = ?, entity_count = ?, position_count = ?,"
                        + " error_message = ?, source_ref = ? WHERE id = ?",
                run.getStatus(), ts(run.getFinishedAt()), run.getFetchedCount(), run.getInsertedCount(),
                run.getDuplicateCount(), run.getRejectedCount(), run.getEntityCount(),
                run.getPositionCount(), run.getErrorMessage(), run.getSourceRef(), run.getId());
        return run;
    }

    @Override
    public CollectionRun findById(Long id) {
        if (id == null) {
            return null;
        }
        List<CollectionRun> list = jdbc.query("SELECT * FROM collection_run WHERE id = ?", mapper, id);
        return list.isEmpty() ? null : list.get(0);
    }

    @Override
    public List<CollectionRun> findRecent(Long taskId, int limit) {
        int size = limit <= 0 ? 20 : Math.min(limit, 200);
        if (taskId == null) {
            return jdbc.query("SELECT * FROM collection_run ORDER BY id DESC LIMIT ?", mapper, size);
        }
        return jdbc.query("SELECT * FROM collection_run WHERE task_id = ? ORDER BY id DESC LIMIT ?",
                mapper, taskId, size);
    }
}
