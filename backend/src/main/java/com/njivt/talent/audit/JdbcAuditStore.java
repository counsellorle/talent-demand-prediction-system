package com.njivt.talent.audit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * P1 / REQ-18 / AC-25 / INV-07：审计日志 JDBC 存储（写 V9 建的 audit_log 表）。
 *
 * <p>修复前 V9 迁移建了 audit_log 却全项目零引用，审计只存在内存 ArrayList：
 * 重启即清空、长跑无界增长。这里把审计真正落库。</p>
 *
 * <p><b>故障语义</b>：审计表不可用时不得把业务打挂（登录不能因为审计写失败就登录不了），
 * 因此 append 捕获异常、记 error 日志，并把这条日志放进进程内的降级副本；
 * 降级副本会在 findAll 时与库中记录合并返回，保证「本次进程内仍可查到」。
 * 代价是库恢复前的那批日志只在本进程可见——所以运维侧必须对审计写入失败告警。</p>
 */
public class JdbcAuditStore implements AuditStore {

    private static final Logger log = LoggerFactory.getLogger(JdbcAuditStore.class);

    private static final String INSERT_SQL =
            "INSERT INTO audit_log (actor, operation, detail, result, trace_id, timestamp) "
                    + "VALUES (?, ?, ?, ?, ?, ?)";

    private static final String SELECT_SQL =
            "SELECT id, actor, operation, detail, result, trace_id, timestamp "
                    + "FROM audit_log ORDER BY id";

    private static final String PAGE_SQL =
            "SELECT id, actor, operation, detail, result, trace_id, timestamp "
                    + "FROM audit_log ORDER BY id DESC LIMIT ?";

    private static final String PAGE_BEFORE_SQL =
            "SELECT id, actor, operation, detail, result, trace_id, timestamp "
                    + "FROM audit_log WHERE id < ? ORDER BY id DESC LIMIT ?";

    private final JdbcTemplate jdbc;

    /** 写库失败时的降级副本（仅本进程可见）。 */
    private final List<AuditLog> fallback = Collections.synchronizedList(new ArrayList<AuditLog>());

    public JdbcAuditStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void append(AuditLog entry) {
        try {
            jdbc.update(INSERT_SQL,
                    entry.getActor(),
                    entry.getOperation(),
                    entry.getDetail(),
                    entry.getResult(),
                    entry.getTraceId(),
                    new Timestamp(entry.getTimestamp().getTime()));
        } catch (RuntimeException e) {
            log.error("审计日志写库失败，已降级为进程内副本（不影响业务）：operation={}, traceId={}",
                    entry.getOperation(), entry.getTraceId(), e);
            fallback.add(entry);
        }
    }

    @Override
    public List<AuditLog> findAll() {
        List<AuditLog> all = new ArrayList<AuditLog>();
        try {
            List<AuditLog> rows = jdbc.query(SELECT_SQL, JdbcAuditStore::mapRow);
            if (rows != null) {
                all.addAll(rows);
            }
        } catch (RuntimeException e) {
            log.error("审计日志读取失败，仅返回本次进程的降级副本", e);
        }
        synchronized (fallback) {
            all.addAll(fallback);
        }
        all.sort(Comparator.comparing(AuditLog::getTimestamp).thenComparing(AuditLog::getId));
        return all;
    }

    /**
     * 游标分页下推到 SQL：只取最近 N 条（id 倒序），再翻正成时间正序。
     * 修复前是 `ORDER BY id` 全表读取——登录也写这张表，跑久了审计页会越来越慢。
     */
    @Override
    public List<AuditLog> findPage(Long beforeId, int limit) {
        List<AuditLog> rows;
        try {
            List<AuditLog> desc = beforeId == null
                    ? jdbc.query(PAGE_SQL, JdbcAuditStore::mapRow, limit)
                    : jdbc.query(PAGE_BEFORE_SQL, JdbcAuditStore::mapRow, beforeId, limit);
            rows = desc == null ? new ArrayList<AuditLog>() : new ArrayList<AuditLog>(desc);
        } catch (RuntimeException e) {
            log.error("审计日志分页读取失败，仅返回本次进程的降级副本", e);
            rows = new ArrayList<AuditLog>();
        }
        synchronized (fallback) {
            for (AuditLog entry : fallback) {
                if ((beforeId == null || entry.getId() < beforeId)
                        && !containsId(rows, entry.getId())) {
                    rows.add(entry);
                }
            }
        }
        Collections.reverse(rows);
        return rows.size() > limit ? new ArrayList<AuditLog>(rows.subList(rows.size() - limit, rows.size())) : rows;
    }

    private static boolean containsId(List<AuditLog> rows, long id) {
        for (AuditLog row : rows) {
            if (row.getId() == id) return true;
        }
        return false;
    }

    /** 行映射（包级可见，便于单测直接验证字段对应关系）。 */
    static AuditLog mapRow(ResultSet rs, int rowNum) throws SQLException {
        Timestamp ts = rs.getTimestamp("timestamp");
        return new AuditLog(
                rs.getLong("id"),
                rs.getString("actor"),
                rs.getString("operation"),
                rs.getString("detail"),
                rs.getString("result"),
                rs.getString("trace_id"),
                ts == null ? null : new java.util.Date(ts.getTime()));
    }
}
