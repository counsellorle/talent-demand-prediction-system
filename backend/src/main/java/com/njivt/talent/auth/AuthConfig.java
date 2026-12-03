package com.njivt.talent.auth;

import com.njivt.talent.audit.AuditController;
import com.njivt.talent.audit.AuditService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;

/**
 * M6 安全域装配（T-053~T-058）：
 * - JWT 签发/校验（app.jwt.*，secret 缺失启动快速失败）；
 * - 刷新令牌存储：Redis（REFRESH_STORE=redis）/ 内存（默认，联调）；
 * - RBAC / 三员分立 / 双人复核策略；
 * - 审计服务与控制器。
 */
@Configuration
public class AuthConfig {

    @Bean
    public JwtTokenService jwtTokenService(
            @Value("${app.jwt.secret:}") String secret,
            @Value("${app.jwt.access-token-ttl-hours:2}") int accessHours,
            @Value("${app.jwt.refresh-token-ttl-days:7}") int refreshDays) {
        return new JwtTokenService(secret, accessHours, refreshDays);
    }

    /** 刷新令牌存储：默认内存（联调）；Redis 由 spring.data.redis 自动配置的 StringRedisTemplate 注入。 */
    @Bean
    public RefreshTokenStore refreshTokenStore(
            @Value("${app.auth.refresh-store:memory}") String storeType,
            ObjectProvider<StringRedisTemplate> redisTemplateProvider) {
        if ("redis".equalsIgnoreCase(storeType)) {
            // 延迟取 RedisTemplate，避免无 Redis 环境下联调启动失败
            return new RedisRefreshTokenStore(redisTemplateProvider);
        }
        return new InMemoryRefreshTokenStore();
    }

    @Bean
    public RbacPolicy rbacPolicy() {
        return new RbacPolicy();
    }

    @Bean
    public DualReviewService dualReviewService() {
        return new DualReviewService();
    }

    @Bean
    public AuditService auditService() {
        return new AuditService();
    }

    /**
     * T-053/055 JWT 认证过滤器（AC-31）：生产开启后，受保护端点须 Bearer 令牌，
     * 角色从令牌解析注入（不可伪造）。默认关闭以便前后端联调；生产设 app.auth.jwt-filter-enabled=true。
     */
    @Bean
    public FilterRegistrationBean<JwtAuthFilter> jwtAuthFilter(
            JwtTokenService jwt,
            @Value("${app.auth.jwt-filter-enabled:false}") boolean enabled) {
        FilterRegistrationBean<JwtAuthFilter> reg = new FilterRegistrationBean<>();
        reg.setFilter(new JwtAuthFilter(jwt));
        reg.addUrlPatterns("/api/v1/*");
        reg.setName("jwtAuthFilter");
        reg.setEnabled(enabled);
        reg.setOrder(org.springframework.core.Ordered.HIGHEST_PRECEDENCE + 20);
        return reg;
    }

    /** 用户凭证目录：来自 app.auth.accounts（环境变量 AUTH_ACCOUNTS），口令 SHA-256，不入库明文。 */
    @Bean
    public AuthService.UserDirectory userDirectory(
            @Value("${app.auth.accounts:}") String accountsConfig) {
        return new ConfigurableUserDirectory(accountsConfig);
    }

    @Bean
    public AuthService authService(JwtTokenService jwt, RefreshTokenStore store,
                                   AuditService audit, AuthService.UserDirectory directory) {
        return new AuthService(jwt, store, audit, directory);
    }

    // AuditController / AuthController 由 @RestController 组件扫描注册。
}
