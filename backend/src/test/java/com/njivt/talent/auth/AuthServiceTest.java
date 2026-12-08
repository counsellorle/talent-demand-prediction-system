package com.njivt.talent.auth;

import com.njivt.talent.audit.AuditService;
import com.njivt.talent.common.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * M6 / T-053/054 / AC-23/27 / ADR-04：登录与刷新编排（先证后码）。
 * - 登录成功签发 access + refresh 令牌；
 * - 密码错误显式拒绝（不签发令牌）；
 * - 刷新令牌有效换发新 access；失效拒绝并要求重新登录；
 * - 登录/刷新写审计日志（脱敏）。
 */
class AuthServiceTest {

    private AuthService service;
    private JwtTokenService jwt;
    private RefreshTokenStore store;
    private AuditService audit;
    private AuthService.UserDirectory directory;

    @BeforeEach
    void setUp() {
        jwt = new JwtTokenService("m6-auth-secret-for-unit-test-32chars-min", 2, 7);
        store = new InMemoryRefreshTokenStore();
        audit = new AuditService();
        // 内存用户目录：用户名 → (口令, 角色)
        directory = new AuthService.UserDirectory() {
            public boolean verify(String username, String password) {
                if ("sysadmin".equals(username)) return "Admin@123".equals(password);
                if ("teacher01".equals(username)) return "Teacher@123".equals(password);
                if ("auditor01".equals(username)) return "Audit@123".equals(password);
                return false;
            }
            public Role roleOf(String username) {
                if ("sysadmin".equals(username)) return Role.SYSTEM_ADMIN;
                if ("auditor01".equals(username)) return Role.AUDITOR;
                return Role.TEACHER;
            }
        };
        service = new AuthService(jwt, store, audit, directory);
    }

    @Test
    void 登录成功签发双令牌() {
        AuthService.TokenPair pair = service.login("sysadmin", "Admin@123");
        assertNotNull(pair.getAccessToken());
        assertNotNull(pair.getRefreshToken());
        assertEquals(2 * 3600L * 1000L, pair.getExpiresInMs());
        JwtTokenService.AccessTokenClaims claims = jwt.parseAccessToken(pair.getAccessToken());
        assertEquals("sysadmin", claims.getSubject());
        assertTrue(claims.getRoles().contains("SYSTEM_ADMIN"));
        assertTrue(store.isValid("sysadmin", pair.getRefreshToken()));
    }

    @Test
    void 密码错误显式拒绝且不签发令牌() {
        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.login("sysadmin", "wrong-password"));
        assertEquals("E401", ex.getErrorCode().getCode());
    }

    @Test
    void 刷新令牌可换发新访问令牌() {
        AuthService.TokenPair pair = service.login("teacher01", "Teacher@123");
        AuthService.RefreshedToken refreshed = service.refresh("teacher01", pair.getRefreshToken());
        assertNotNull(refreshed.getAccessToken());
        assertEquals("teacher01", jwt.parseAccessToken(refreshed.getAccessToken()).getSubject());
    }

    @Test
    void 失效刷新令牌被拒绝要求重新登录() {
        AuthService.TokenPair pair = service.login("teacher01", "Teacher@123");
        store.revoke("teacher01");
        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.refresh("teacher01", pair.getRefreshToken()));
        assertEquals("E401", ex.getErrorCode().getCode());
        assertTrue(ex.getMessage().contains("重新登录") || ex.getMessage().contains("失效"));
    }

    @Test
    void 登录写审计日志且口令脱敏() {
        service.login("auditor01", "Audit@123");
        assertEquals(1, audit.queryByOperation("AUTH_LOGIN").size());
        String detail = audit.queryAll().get(0).getDetail();
        assertFalse(detail.contains("Audit@123"), "口令原文不得进审计：" + detail);
        // P1：口令不应进入审计调用链——连掩码后的片段都不该有
        assertFalse(detail.toLowerCase().contains("password"), "审计详情不应携带口令字段：" + detail);
        assertFalse(detail.toLowerCase().contains("pwd"), "审计详情不应携带口令字段：" + detail);
        assertTrue(detail.contains("登录成功"), detail);
    }
}
