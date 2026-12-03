package com.njivt.talent.auth;

import com.njivt.talent.common.exception.BusinessException;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

/**
 * M6 / T-056 / AC-23/24 / INV-06 / C-08：关键操作双人复核（先证后码）。
 * - sensitive_operations 中的操作须两名不同人员复核后方可生效（AC-23）；
 * - 未经复核直接拒绝（AC-24）；
 * - 同一人不能自审自批；
 * - 系统管理员不得作为业务数据审批的复核人（INV-06）；
 * - 非敏感操作无需复核即可执行。
 */
class DualReviewServiceTest {

    private final DualReviewService service = new DualReviewService();

    @Test
    void ac24_关键操作未经复核被拒绝() {
        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.executeSensitive("PERMISSION_APPROVE", "sec-admin-01", null));
        assertEquals("E403", ex.getErrorCode().getCode());
        assertTrue(ex.getMessage().contains("复核"), "须提示需要双人复核");
    }

    @Test
    void ac23_关键操作经双人复核后方可生效() {
        DualReviewService.ReviewResult result = service.executeSensitive(
                "PERMISSION_APPROVE", "sec-admin-01", "sec-admin-02");
        assertNotNull(result);
        assertTrue(result.isApproved());
        assertNotNull(result.getReviewedAt());
    }

    @Test
    void ac23_同一人不能自审自批() {
        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.executeSensitive("BACKUP_RESTORE", "sys-admin-01", "sys-admin-01"));
        assertEquals("E403", ex.getErrorCode().getCode());
        assertTrue(ex.getMessage().contains("同一") || ex.getMessage().contains("不得"),
                "须拒绝自审自批");
    }

    @Test
    void inv06_系统管理员不得作为业务数据审批复核人() {
        // 业务数据审批属敏感操作，系统管理员不得参与（INV-06），角色由注入的解析器判定
        DualReviewService withRoles = new DualReviewService(
                DualReviewService.DEFAULT_SENSITIVE_OPS,
                userId -> "sys-admin-01".equals(userId) ? Role.SYSTEM_ADMIN : Role.PROFESSIONAL_LEAD);
        BusinessException ex = assertThrows(BusinessException.class,
                () -> withRoles.executeSensitive("BUSINESS_DATA_APPROVE", "lead-01", "sys-admin-01"));
        assertEquals("E403", ex.getErrorCode().getCode());
        assertTrue(ex.getMessage().contains("系统管理员") || ex.getMessage().contains("职责"));
    }

    @Test
    void 非敏感操作无需复核直接执行() {
        DualReviewService.ReviewResult result = service.executeSensitive(
                "ANALYSIS_VIEW", "teacher-01", null);
        assertTrue(result.isApproved(), "非敏感操作无需复核");
        assertFalse(result.isSensitive());
    }

    @Test
    void 敏感操作清单可配置且大小写不敏感() {
        DualReviewService custom = new DualReviewService(Arrays.asList("MY_CUSTOM_OP"));
        assertTrue(custom.isSensitive("MY_CUSTOM_OP"));
        assertTrue(custom.isSensitive("my_custom_op"));
        assertFalse(custom.isSensitive("ANALYSIS_VIEW"), "自定义清单应覆盖默认清单");
    }
}
