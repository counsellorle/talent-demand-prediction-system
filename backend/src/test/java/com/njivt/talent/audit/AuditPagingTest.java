package com.njivt.talent.audit;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * P2：审计日志游标分页（AC-25 性能加固）。
 * 修复前一次读全表：登录也写这张表，长期运行后审计页线性变慢。
 */
class AuditPagingTest {

    private static AuditLog entry(long id) {
        return new AuditLog(id, "actor" + id, "AUTH_LOGIN", "登录成功", "success",
                "trace-" + id, new Date(1_700_000_000_000L + id * 1000));
    }

    private static AuditService service(int rows) {
        InMemoryAuditStore store = new InMemoryAuditStore();
        for (int i = 1; i <= rows; i++) store.append(entry(i));
        return new AuditService(store);
    }

    @Test
    void 首页返回最近N条且按时间正序() {
        List<AuditLog> page = service(5).queryPage(null, 2);
        assertEquals(2, page.size());
        assertEquals(4L, page.get(0).getId());
        assertEquals(5L, page.get(1).getId());
    }

    @Test
    void 游标取更早的记录() {
        List<AuditLog> page = service(5).queryPage(4L, 2);
        assertEquals(2, page.size());
        assertEquals(2L, page.get(0).getId());
        assertEquals(3L, page.get(1).getId());
    }

    @Test
    void 页大小被夹紧到上限且不小于1() {
        AuditService svc = service(3);
        assertEquals(3, svc.queryPage(null, null).size());
        assertEquals(1, svc.queryPage(null, 0).size());
        assertTrue(svc.queryPage(null, 100000).size() <= AuditService.MAX_PAGE_SIZE);
    }

    @Test
    void 全量读取仍保留给导出使用() {
        List<AuditLog> all = new ArrayList<AuditLog>(service(7).queryAll());
        assertEquals(7, all.size());
        assertEquals(1L, all.get(0).getId());
    }
}
