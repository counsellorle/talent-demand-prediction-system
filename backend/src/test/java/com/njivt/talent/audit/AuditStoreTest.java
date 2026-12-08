package com.njivt.talent.audit;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.sql.ResultSet;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * P1 / REQ-18 / AC-25 / INV-07：审计日志必须持久化（先证后码）。
 *
 * <p>修复前 {@code AuditService} 只有内存 ArrayList，V9 迁移建的 {@code audit_log}
 * 表全项目零引用：重启即清空、长跑无界增长，"留痕可追溯"实际不成立。
 * 这里要求：</p>
 * <ul>
 *   <li>{@link AuditService} 通过 {@link AuditStore} 扩展点落库，默认内存实现保持测试可用；</li>
 *   <li>{@link JdbcAuditStore} 写 audit_log（含 trace_id），并可从库全量读回；</li>
 *   <li>写库失败不得打断业务（登录不能因为审计表挂了就失败），但必须留降级副本；</li>
 *   <li>导出 CSV 从存储读，导完不改变日志条数。</li>
 * </ul>
 */
class AuditStoreTest {

    @Test
    void 记录经存储落盘并可全量读回() {
        RecordingStore store = new RecordingStore();
        AuditService service = new AuditService(store);
        service.record("sys-admin-01", "SYSTEM_CONFIG", "修改预警阈值", "success");
        service.record("teacher-01", "AUTH_LOGIN", "登录成功", "success");

        assertEquals(2, store.appended.size(), "每条日志都应交给存储");
        assertEquals(2, service.queryAll().size());
        assertEquals("SYSTEM_CONFIG", service.queryAll().get(0).getOperation());
    }

    @Test
    void 按操作类型过滤仍走存储() {
        AuditService service = new AuditService(new InMemoryAuditStore());
        service.record("u1", "AUTH_LOGIN", "登录成功", "success");
        service.record("u1", "AUTH_LOGOUT", "登出", "success");
        assertEquals(1, service.queryByOperation("AUTH_LOGIN").size());
    }

    @Test
    @SuppressWarnings("unchecked")
    void 写库语句覆盖全部审计字段() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.update(anyString(), any(), any(), any(), any(), any(), any())).thenReturn(1);
        JdbcAuditStore store = new JdbcAuditStore(jdbc);

        store.append(new AuditLog(1L, "teacher-01", "AUTH_LOGIN", "登录成功",
                "success", "trace-abc", new Date(1_700_000_000_000L)));

        verify(jdbc).update(contains("INSERT INTO audit_log"),
                eq("teacher-01"), eq("AUTH_LOGIN"), eq("登录成功"),
                eq("success"), eq("trace-abc"), any(Timestamp.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void 写库失败不打断业务且留降级副本() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.update(anyString(), any(), any(), any(), any(), any(), any()))
                .thenThrow(new RuntimeException("db down"));
        JdbcAuditStore store = new JdbcAuditStore(jdbc);
        AuditService service = new AuditService(store);

        assertDoesNotThrow(() -> service.record("u1", "AUTH_LOGIN", "登录成功", "success"),
                "审计表故障不能把登录一起打挂");
        assertEquals(1, service.queryAll().size(), "降级副本应仍可查到这条日志");
        assertEquals("AUTH_LOGIN", service.queryAll().get(0).getOperation());
    }

    @Test
    @SuppressWarnings("unchecked")
    void 库中日志可映射为审计条目() throws Exception {
        ResultSet rs = mock(ResultSet.class);
        when(rs.getLong("id")).thenReturn(7L);
        when(rs.getString("actor")).thenReturn("auditor-01");
        when(rs.getString("operation")).thenReturn("AUDIT_EXPORT");
        when(rs.getString("detail")).thenReturn("导出审计报表");
        when(rs.getString("result")).thenReturn("success");
        when(rs.getString("trace_id")).thenReturn("trace-7");
        when(rs.getTimestamp("timestamp")).thenReturn(new Timestamp(1_700_000_000_000L));

        AuditLog log = JdbcAuditStore.mapRow(rs, 0);
        assertEquals(7L, log.getId());
        assertEquals("auditor-01", log.getActor());
        assertEquals("AUDIT_EXPORT", log.getOperation());
        assertEquals("trace-7", log.getTraceId());
        assertEquals(1_700_000_000_000L, log.getTimestamp().getTime());
    }

    @Test
    @SuppressWarnings("unchecked")
    void 查询从库读取并保持只读语义() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        AuditLog row = new AuditLog(3L, "u", "AUTH_LOGIN", "登录成功", "success", "t", new Date());
        when(jdbc.query(anyString(), any(RowMapper.class)))
                .thenAnswer(inv -> Collections.singletonList(row));
        AuditService service = new AuditService(new JdbcAuditStore(jdbc));

        List<AuditLog> logs = service.queryAll();
        assertEquals(1, logs.size());
        assertThrows(UnsupportedOperationException.class, () -> logs.add(row),
                "查询结果应为不可变视图，审计只读不改");
    }

    /** 测试替身：记录被 append 的条目。 */
    private static final class RecordingStore implements AuditStore {
        final List<AuditLog> appended = new ArrayList<>();

        @Override
        public void append(AuditLog log) {
            appended.add(log);
        }

        @Override
        public List<AuditLog> findAll() {
            return new ArrayList<>(appended);
        }
    }
}
