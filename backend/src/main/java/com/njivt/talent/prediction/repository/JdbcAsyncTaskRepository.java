package com.njivt.talent.prediction.repository;

import com.njivt.talent.common.persistence.JdbcSupport;
import com.njivt.talent.prediction.domain.AsyncTask;
import com.njivt.talent.prediction.domain.TaskStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.util.List;

/**
 * 异步任务 JDBC 仓储（M7 / T-034）。
 * 幂等键 (task_type, biz_key) 由唯一索引兜底；save 对已存在任务做状态更新。
 */
public class JdbcAsyncTaskRepository extends JdbcSupport implements AsyncTaskRepository {

    private final RowMapper<AsyncTask> mapper = (rs, rowNum) -> {
        AsyncTask task = new AsyncTask(rs.getLong("id"),
                rs.getString("task_type"), rs.getString("biz_key"));
        task.setStatus(TaskStatus.valueOf(rs.getString("status")));
        task.setProgress(rs.getInt("progress"));
        task.setErrorContext(rs.getString("error_context"));
        task.setRetryCount(rs.getInt("retry_count"));
        task.setPayload(rs.getString("payload"));
        return task;
    };

    public JdbcAsyncTaskRepository(JdbcTemplate jdbc) {
        super(jdbc);
    }

    @Override
    public AsyncTask save(AsyncTask task) {
        if (task.getId() == null) {
            long id = insert("INSERT INTO async_task(task_type, biz_key, status, progress, error_context,"
                            + " retry_count, payload) VALUES(?,?,?,?,?,?,?)",
                    task.getTaskType(), task.getBizKey(), task.getStatus().name(),
                    task.getProgress(), task.getErrorContext(), task.getRetryCount(), task.getPayload());
            task.setId(id);
            return task;
        }
        update("UPDATE async_task SET status = ?, progress = ?, error_context = ?, retry_count = ?, payload = ?"
                        + " WHERE id = ?",
                task.getStatus().name(), task.getProgress(), task.getErrorContext(),
                task.getRetryCount(), task.getPayload(), task.getId());
        return task;
    }

    @Override
    public AsyncTask findById(Long id) {
        if (id == null) {
            return null;
        }
        List<AsyncTask> list = jdbc.query("SELECT * FROM async_task WHERE id = ?", mapper, id);
        return list.isEmpty() ? null : list.get(0);
    }

    @Override
    public AsyncTask findByBizKey(String taskType, String bizKey) {
        List<AsyncTask> list = jdbc.query(
                "SELECT * FROM async_task WHERE task_type = ? AND biz_key = ?", mapper, taskType, bizKey);
        return list.isEmpty() ? null : list.get(0);
    }

    @Override
    public List<AsyncTask> findAll() {
        return jdbc.query("SELECT * FROM async_task ORDER BY id DESC", mapper);
    }
}
