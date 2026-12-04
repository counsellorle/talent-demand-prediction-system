package com.njivt.talent.auth;

import com.njivt.talent.common.exception.BusinessException;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * M9 账号维护（先证后码）：
 * - 页面新增的账号必须能用新口令登录（否则"能建不能登"就是假功能）；
 * - 口令策略、用户名唯一、角色合法性显式拒绝（E400）；
 * - 三员分立守卫：不能删除自己、不能把最后一个系统管理员删掉或降级。
 */
class AccountAdminTest {

    private ConfigurableUserDirectory directory() {
        // 口令 123456 → SHA-256 摘要，与 AUTH_ACCOUNTS 线上格式一致
        String seed = "sysadmin:" + ConfigurableUserDirectory.sha256("Admin@123") + ":SYSTEM_ADMIN";
        return new ConfigurableUserDirectory(seed);
    }

    @Test
    void 新增账号后可用新口令登录且角色生效() {
        ConfigurableUserDirectory dir = directory();
        dir.create("analyst02", "Analyst@2026", "DATA_ANALYST", "联调账号");

        assertTrue(dir.verify("analyst02", "Analyst@2026"));
        assertFalse(dir.verify("analyst02", "wrong-pass"));
        assertEquals(Role.DATA_ANALYST, dir.roleOf("analyst02"));
    }

    @Test
    void 用户名重复与弱口令显式拒绝() {
        ConfigurableUserDirectory dir = directory();
        dir.create("teacher09", "Teacher@2026", "TEACHER", null);

        BusinessException dup = assertThrows(BusinessException.class,
                () -> dir.create("teacher09", "Teacher@2026", "TEACHER", null));
        assertEquals("E400", dup.getErrorCode().getCode());

        BusinessException weak = assertThrows(BusinessException.class,
                () -> dir.create("teacher10", "123456", "TEACHER", null));
        assertEquals("E400", weak.getErrorCode().getCode());

        BusinessException badName = assertThrows(BusinessException.class,
                () -> dir.create("1bad name", "Teacher@2026", "TEACHER", null));
        assertEquals("E400", badName.getErrorCode().getCode());
    }

    @Test
    void 停用后无法登录_启用后恢复() {
        ConfigurableUserDirectory dir = directory();
        AccountAdmin.AccountRecord rec = dir.create("auditor02", "Auditor@2026", "AUDITOR", null);

        dir.update(rec.getId(), null, "DISABLED", null, null, "sysadmin");
        assertFalse(dir.verify("auditor02", "Auditor@2026"));

        dir.update(rec.getId(), null, "ENABLED", null, null, "sysadmin");
        assertTrue(dir.verify("auditor02", "Auditor@2026"));
    }

    @Test
    void 重置口令后旧口令失效() {
        ConfigurableUserDirectory dir = directory();
        AccountAdmin.AccountRecord rec = dir.create("lead02", "Lead@20260", "PROFESSIONAL_LEAD", null);

        dir.update(rec.getId(), null, null, "Lead@20261", null, "sysadmin");

        assertFalse(dir.verify("lead02", "Lead@20260"));
        assertTrue(dir.verify("lead02", "Lead@20261"));
    }

    @Test
    void 不能删除自己_也不能删掉最后一个系统管理员() {
        ConfigurableUserDirectory dir = directory();
        List<AccountAdmin.AccountRecord> list = dir.list();
        assertEquals(1, list.size());
        Long adminId = list.get(0).getId();

        BusinessException self = assertThrows(BusinessException.class,
                () -> dir.delete(adminId, "sysadmin"));
        assertTrue(self.getMessage().contains("自己"));

        // 换个操作人来删唯一管理员：仍应被拦住（不是"换个人就能删"）
        BusinessException last = assertThrows(BusinessException.class,
                () -> dir.delete(adminId, "teacher09"));
        assertTrue(last.getMessage().contains("最后一个系统管理员"));
    }

    @Test
    void 不能把唯一管理员降级为其他角色() {
        ConfigurableUserDirectory dir = directory();
        Long adminId = dir.list().get(0).getId();

        BusinessException e = assertThrows(BusinessException.class,
                () -> dir.update(adminId, "TEACHER", null, null, null, "sysadmin"));
        assertEquals("E400", e.getErrorCode().getCode());
    }

    @Test
    void 有两个管理员时可以删除其中一个() {
        ConfigurableUserDirectory dir = directory();
        AccountAdmin.AccountRecord second = dir.create("sysadmin2", "Admin@2026x", "SYSTEM_ADMIN", null);

        dir.delete(second.getId(), "sysadmin");

        assertEquals(1, dir.list().size());
        assertNull(dir.roleOf("sysadmin2"));
    }
}
