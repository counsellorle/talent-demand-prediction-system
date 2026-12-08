package com.njivt.talent.auth;

import com.njivt.talent.audit.AuditService;
import com.njivt.talent.common.exception.BusinessException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * P2：登录失败限流（AC-23 加固）。
 * 修复前 auth 包无任何失败计数，账号可在页面增删，爆破面大。
 */
class LoginAttemptLimiterTest {

    private static final String SECRET = "test-secret-for-login-limiter-0123456789";

    private AuthService service(int maxFailures) {
        ConfigurableUserDirectory dir = new ConfigurableUserDirectory(
                "teacher01:" + AccountRules.hash("Teach@2026") + ":TEACHER");
        return new AuthService(
                new JwtTokenService(SECRET, 2, 7),
                new InMemoryRefreshTokenStore(),
                new AuditService(),
                dir,
                new InMemoryLoginAttemptLimiter(maxFailures, 15));
    }

    @Test
    void 失败达阈值后锁定且正确口令也被拒() {
        AuthService svc = service(3);
        for (int i = 0; i < 3; i++) {
            assertThrows(BusinessException.class, () -> svc.login("teacher01", "wrong"));
        }
        BusinessException ex = assertThrows(BusinessException.class,
                () -> svc.login("teacher01", "Teach@2026"));
        assertTrue(ex.getMessage().contains("锁定"), "锁定期间应明确提示，实际：" + ex.getMessage());
    }

    @Test
    void 锁定按账号归一化_大小写不绕过() {
        AuthService svc = service(2);
        assertThrows(BusinessException.class, () -> svc.login("Teacher01", "wrong"));
        assertThrows(BusinessException.class, () -> svc.login("teacher01", "wrong"));
        assertThrows(BusinessException.class, () -> svc.login("TEACHER01", "Teach@2026"));
    }

    @Test
    void 登录成功清零计数_不影响后续正常登录() {
        AuthService svc = service(3);
        assertThrows(BusinessException.class, () -> svc.login("teacher01", "wrong"));
        assertThrows(BusinessException.class, () -> svc.login("teacher01", "wrong"));
        svc.login("teacher01", "Teach@2026");           // 成功后清零
        assertThrows(BusinessException.class, () -> svc.login("teacher01", "wrong"));
        svc.login("teacher01", "Teach@2026");           // 仍能登录，未被锁定
    }

    @Test
    void 锁定事件写入审计() {
        AuditService audit = new AuditService();
        ConfigurableUserDirectory dir = new ConfigurableUserDirectory(
                "teacher01:" + AccountRules.hash("Teach@2026") + ":TEACHER");
        AuthService svc = new AuthService(new JwtTokenService(SECRET, 2, 7),
                new InMemoryRefreshTokenStore(), audit, dir,
                new InMemoryLoginAttemptLimiter(1, 15));
        assertThrows(BusinessException.class, () -> svc.login("teacher01", "wrong"));
        assertThrows(BusinessException.class, () -> svc.login("teacher01", "Teach@2026"));
        boolean logged = false;
        for (com.njivt.talent.audit.AuditLog l : audit.queryByOperation("AUTH_LOGIN")) {
            if (l.getDetail() != null && l.getDetail().contains("锁定")) logged = true;
        }
        assertTrue(logged, "锁定拒绝应留审计痕迹");
    }

    @Test
    void 未达阈值时正确口令可正常登录() {
        AuthService svc = service(5);
        assertThrows(BusinessException.class, () -> svc.login("teacher01", "wrong"));
        assertFalse(svc.login("teacher01", "Teach@2026").getAccessToken().isEmpty());
        assertEquals(1, svc.listAccounts().size());
    }
}
