package com.njivt.talent.auth;

import com.njivt.talent.common.exception.BusinessException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * M6 / T-055 / T-057 / AC-25/30/31 / INV-06/07/08：
 * RBAC 角色-功能-数据三维权限 + 三员分立（先证后码）。
 * - AC-25 审计员只读，不可修改任何业务/配置数据；
 * - AC-30 三员各司其职：系统管理员不审批业务数据、安全管理员不维护账号、审计员只读；
 * - AC-31 越权操作被拒绝并提示职责边界。
 */
class RbacPolicyTest {

    private final RbacPolicy policy = new RbacPolicy();

    // ---------- AC-25 审计员只读 ----------
    @Test
    void ac25_审计员可读审计日志与导出报表() {
        assertTrue(policy.hasPermission(Role.AUDITOR, Permission.AUDIT_LOG_VIEW));
        assertTrue(policy.hasPermission(Role.AUDITOR, Permission.AUDIT_EXPORT));
    }

    @Test
    void ac25_审计员不可修改任何业务或配置数据() {
        for (Permission p : Permission.values()) {
            if (p.isWrite()) {
                assertFalse(policy.hasPermission(Role.AUDITOR, p),
                        "审计员不得拥有写权限: " + p);
            }
        }
        BusinessException ex = assertThrows(BusinessException.class,
                () -> policy.assertPermission(Role.AUDITOR, Permission.SYSTEM_CONFIG));
        assertEquals("E403", ex.getErrorCode().getCode());
    }

    // ---------- AC-30 三员分立 ----------
    @Test
    void ac30_系统管理员管运维但不审批业务数据() {
        assertTrue(policy.hasPermission(Role.SYSTEM_ADMIN, Permission.USER_MANAGE));
        assertTrue(policy.hasPermission(Role.SYSTEM_ADMIN, Permission.SYSTEM_CONFIG));
        assertTrue(policy.hasPermission(Role.SYSTEM_ADMIN, Permission.TASK_SCHEDULE));
        assertTrue(policy.hasPermission(Role.SYSTEM_ADMIN, Permission.BACKUP_RESTORE));
        assertFalse(policy.hasPermission(Role.SYSTEM_ADMIN, Permission.BUSINESS_DATA_APPROVE),
                "INV-06 系统管理员不得参与业务数据审批");
        assertFalse(policy.hasPermission(Role.SYSTEM_ADMIN, Permission.PERMISSION_APPROVE),
                "权限分配审批属安全管理员职责");
    }

    @Test
    void ac30_安全管理员管权限策略但不维护账号不审批业务数据() {
        assertTrue(policy.hasPermission(Role.SECURITY_ADMIN, Permission.PERMISSION_APPROVE));
        assertTrue(policy.hasPermission(Role.SECURITY_ADMIN, Permission.SECURITY_POLICY_CONFIG));
        assertFalse(policy.hasPermission(Role.SECURITY_ADMIN, Permission.USER_MANAGE),
                "安全管理员不维护用户账号（OPEN-02）");
        assertFalse(policy.hasPermission(Role.SECURITY_ADMIN, Permission.BUSINESS_DATA_APPROVE),
                "安全管理员不审批业务数据（OPEN-02）");
    }

    @Test
    void ac30_审计员仅只读且三员职责无重叠() {
        assertTrue(policy.isReadOnly(Role.AUDITOR));
        assertFalse(policy.isReadOnly(Role.SYSTEM_ADMIN));
        assertFalse(policy.isReadOnly(Role.SECURITY_ADMIN));
        // 三员互斥：不存在一个角色同时拥有账号维护与权限审批与审计导出
        assertFalse(policy.hasPermission(Role.SYSTEM_ADMIN, Permission.AUDIT_EXPORT));
        assertFalse(policy.hasPermission(Role.SECURITY_ADMIN, Permission.AUDIT_EXPORT));
        assertFalse(policy.hasPermission(Role.AUDITOR, Permission.USER_MANAGE));
    }

    // ---------- AC-31 越权拒绝 ----------
    @Test
    void ac31_系统管理员越权审批业务数据被拒绝并提示职责边界() {
        BusinessException ex = assertThrows(BusinessException.class,
                () -> policy.assertPermission(Role.SYSTEM_ADMIN, Permission.BUSINESS_DATA_APPROVE));
        assertEquals("E403", ex.getErrorCode().getCode());
        assertTrue(ex.getMessage().contains("职责") || ex.getMessage().contains("权限"),
                "须提示职责边界，不产生越权结果");
    }

    @Test
    void ac31_安全管理员越权维护用户账号被拒绝() {
        BusinessException ex = assertThrows(BusinessException.class,
                () -> policy.assertPermission(Role.SECURITY_ADMIN, Permission.USER_MANAGE));
        assertEquals("E403", ex.getErrorCode().getCode());
    }

    @Test
    void ac31_审计员越权修改配置被拒绝() {
        BusinessException ex = assertThrows(BusinessException.class,
                () -> policy.assertPermission(Role.AUDITOR, Permission.BACKUP_RESTORE));
        assertEquals("E403", ex.getErrorCode().getCode());
    }

    // ---------- 业务角色基本权限（防回归） ----------
    @Test
    void 专业负责人可审批课程更新与确认调整建议() {
        assertTrue(policy.hasPermission(Role.PROFESSIONAL_LEAD, Permission.COURSE_UPDATE_APPROVE));
        assertTrue(policy.hasPermission(Role.PROFESSIONAL_LEAD, Permission.ADJUSTMENT_CONFIRM));
        assertTrue(policy.hasPermission(Role.PROFESSIONAL_LEAD, Permission.ANALYSIS_VIEW));
    }

    @Test
    void 教师可提交更新建议但不可审批() {
        assertTrue(policy.hasPermission(Role.TEACHER, Permission.COURSE_UPDATE_SUBMIT));
        assertFalse(policy.hasPermission(Role.TEACHER, Permission.COURSE_UPDATE_APPROVE));
    }

    @Test
    void 数据分析员可采集配置与标签校正但不可审批业务数据() {
        assertTrue(policy.hasPermission(Role.DATA_ANALYST, Permission.COLLECTION_CONFIG));
        assertTrue(policy.hasPermission(Role.DATA_ANALYST, Permission.TAG_CORRECT));
        assertFalse(policy.hasPermission(Role.DATA_ANALYST, Permission.BUSINESS_DATA_APPROVE));
    }

    // ---------- REQ-16：编制流程必须能走到「导出」 ----------
    @Test
    void req16_报告编制者必须能导出报告() {
        assertTrue(policy.hasPermission(Role.DATA_ANALYST, Permission.REPORT_COMPILE),
                "数据分析员负责报告编制（spec 4.2）");
        assertTrue(policy.hasPermission(Role.DATA_ANALYST, Permission.REPORT_EXPORT),
                "REQ-16 关键流程含「导出」一步，编制者必须能导出，否则流程断在最后一步");
    }

    @Test
    void req16_报告导出与资源下载是两项独立权限() {
        // 报告导出不等于课程/项目资源下载（spec 4.2 教师条的"资源下载"指后者）
        assertNotEquals(Permission.REPORT_EXPORT, Permission.RESOURCE_DOWNLOAD);
        assertFalse(policy.hasPermission(Role.DATA_ANALYST, Permission.RESOURCE_DOWNLOAD),
                "数据分析员不应因导出报告而获得课程/项目资源下载");
    }

    @Test
    void req16_三员不持有报告导出权限() {
        for (Role role : new Role[]{Role.SYSTEM_ADMIN, Role.SECURITY_ADMIN, Role.AUDITOR}) {
            assertFalse(policy.hasPermission(role, Permission.REPORT_EXPORT),
                    "三员分立：业务报告导出不属管理/审计职责: " + role);
        }
    }

    @Test
    void 数据范围三维模型可查询() {
        assertEquals(DataScope.SYSTEM_CONFIG, policy.dataScopeOf(Role.SYSTEM_ADMIN, Permission.SYSTEM_CONFIG));
        assertEquals(DataScope.AUDIT_LOG, policy.dataScopeOf(Role.AUDITOR, Permission.AUDIT_LOG_VIEW));
        assertEquals(DataScope.PERMISSION_POLICY, policy.dataScopeOf(Role.SECURITY_ADMIN, Permission.PERMISSION_APPROVE));
    }
}
