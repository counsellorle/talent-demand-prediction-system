package com.njivt.talent.auth;

import com.njivt.talent.audit.AuditController;
import com.njivt.talent.audit.AuditService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

import static org.junit.jupiter.api.Assertions.*;

/**
 * M6 安全域 Spring 上下文装配验证：JWT/RBAC/双人复核/审计/认证 Bean 无冲突。
 * 排除 DataSource/Flyway/MyBatis/JDBC 指标（需真实库，由全量 SmokeTest 覆盖）。
 */
@SpringBootTest(properties = {
        "spring.autoconfigure.exclude="
                + "org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration,"
                + "org.springframework.boot.autoconfigure.flyway.FlywayAutoConfiguration,"
                + "com.baomidou.mybatisplus.autoconfigure.MybatisPlusAutoConfiguration,"
                + "org.springframework.boot.actuate.autoconfigure.metrics.jdbc.DataSourceMetricsExportAutoConfiguration"
})
@TestPropertySource(properties = {
        "app.jwt.secret=test-secret-for-context-load",
        "app.ai-service.api-key=test-key",
        "app.ai-service.llm-gateway-url=http://localhost:9999/v1",
        "app.vector.store=memory",
        "app.report.output-dir=.cache/tmp/auth-context-test",
        "app.auth.refresh-store=memory"
})
class AuthContextTest {

    @Autowired private JwtTokenService jwtTokenService;
    @Autowired private RefreshTokenStore refreshTokenStore;
    @Autowired private RbacPolicy rbacPolicy;
    @Autowired private DualReviewService dualReviewService;
    @Autowired private AuditService auditService;
    @Autowired private AuditController auditController;
    @Autowired private AuthController authController;
    @Autowired private AuthService authService;

    @Test
    void securityBeansWired() {
        assertNotNull(jwtTokenService);
        assertNotNull(refreshTokenStore);
        assertTrue(refreshTokenStore instanceof InMemoryRefreshTokenStore);
        assertNotNull(rbacPolicy);
        assertNotNull(dualReviewService);
        assertNotNull(auditService);
        assertNotNull(auditController);
        assertNotNull(authController);
        assertNotNull(authService);
    }
}
