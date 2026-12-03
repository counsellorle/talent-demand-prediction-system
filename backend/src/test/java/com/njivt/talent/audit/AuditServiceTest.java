package com.njivt.talent.audit;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * M6 / T-058 / AC-25 / REQ-18 / INV-07：审计日志领域（先证后码）。
 * - 操作与登录日志可记录；
 * - 全量日志只读可查；
 * - 敏感字段（口令/令牌/隐私）脱敏，不落明文；
 * - 审计报表可导出（CSV 文本）。
 */
class AuditServiceTest {

    @Test
    void ac25_操作日志可记录并查询() {
        AuditService service = new AuditService();
        service.record("sys-admin-01", "SYSTEM_CONFIG", "修改预警阈值", "success");
        service.record("teacher-01", "ANALYSIS_VIEW", "查询技能趋势", "success");
        List<AuditLog> logs = service.queryAll();
        assertEquals(2, logs.size());
        assertEquals("SYSTEM_CONFIG", logs.get(0).getOperation());
        assertNotNull(logs.get(0).getTimestamp());
        assertNotNull(logs.get(0).getTraceId());
    }

    @Test
    void ac25_敏感字段不落明文() {
        AuditService service = new AuditService();
        service.record("user-01", "AUTH_LOGIN", "登录 password=123456 token=abc123def456", "success");
        AuditLog log = service.queryAll().get(0);
        String detail = log.getDetail();
        assertFalse(detail.contains("123456"), "口令不得明文记录");
        assertFalse(detail.contains("abc123def456"), "令牌不得明文记录");
        assertTrue(detail.contains("***"), "敏感字段应脱敏");
    }

    @Test
    void ac25_登录审计可记录() {
        AuditService service = new AuditService();
        service.record("user-01", "AUTH_LOGIN", "登录成功", "success");
        service.record("user-02", "AUTH_LOGIN", "密码错误", "failure");
        assertEquals(2, service.queryAll().size());
        assertEquals("failure", service.queryAll().get(1).getResult());
    }

    @Test
    void ac25_审计报表可导出且只读() {
        AuditService service = new AuditService();
        service.record("user-01", "BACKUP_RESTORE", "执行备份", "success");
        String csv = service.exportCsv();
        assertTrue(csv.contains("operation") || csv.contains("操作"), "导出应含表头");
        assertTrue(csv.contains("BACKUP_RESTORE"));
        // 导出不改变原始日志
        assertEquals(1, service.queryAll().size());
    }
}
