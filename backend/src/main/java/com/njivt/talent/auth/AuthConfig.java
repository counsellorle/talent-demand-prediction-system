package com.njivt.talent.auth;

import com.njivt.talent.audit.AuditController;
import com.njivt.talent.audit.AuditService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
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

    /**
     * P1 / REQ-18 / AC-25：审计服务。有 JdbcTemplate 时落 audit_log 表（重启不丢、可追溯），
     * 否则内存存储（测试/无库联调）。修复前固定内存实现，与 V9 建的 audit_log 表零引用。
     */
    @Bean
    public AuditService auditService(
            ObjectProvider<org.springframework.jdbc.core.JdbcTemplate> jdbcProvider) {
        org.springframework.jdbc.core.JdbcTemplate jdbc = jdbcProvider.getIfAvailable();
        if (jdbc != null) {
            return new AuditService(new com.njivt.talent.audit.JdbcAuditStore(jdbc));
        }
        return new AuditService();
    }

    /**
     * T-053/055 JWT 认证过滤器（AC-31）：开启后受保护端点须 Bearer 令牌，
     * 角色从令牌解析注入（不可伪造）。生产默认开启；无库联调须显式设
     * app.auth.jwt-filter-enabled=false 才关闭（失败显式，不给"忘了配"留口子）。
     */
    @Bean
    public FilterRegistrationBean<JwtAuthFilter> jwtAuthFilter(
            JwtTokenService jwt,
            @Value("${app.auth.jwt-filter-enabled:true}") boolean enabled) {
        FilterRegistrationBean<JwtAuthFilter> reg = new FilterRegistrationBean<>();
        reg.setFilter(new JwtAuthFilter(jwt));
        reg.addUrlPatterns("/api/v1/*");
        reg.setName("jwtAuthFilter");
        reg.setEnabled(enabled);
        reg.setOrder(org.springframework.core.Ordered.HIGHEST_PRECEDENCE + 20);
        return reg;
    }

    /**
     * P0 端点级授权过滤器（AC-31）：在 JwtAuthFilter 之后执行，按
     * {@link EndpointAccessPolicy} 断言权限，未登记端点默认拒绝。
     * 与认证过滤器共用同一开关，避免"只认证不鉴权"的半开状态。
     */
    @Bean
    public FilterRegistrationBean<EndpointPermissionFilter> endpointPermissionFilter(
            RbacPolicy rbac,
            @Value("${app.auth.jwt-filter-enabled:true}") boolean enabled) {
        FilterRegistrationBean<EndpointPermissionFilter> reg = new FilterRegistrationBean<>();
        reg.setFilter(new EndpointPermissionFilter(rbac));
        reg.addUrlPatterns("/api/v1/*");
        reg.setName("endpointPermissionFilter");
        reg.setEnabled(enabled);
        reg.setOrder(org.springframework.core.Ordered.HIGHEST_PRECEDENCE + 21);
        return reg;
    }

    /**
     * 用户凭证目录：有 JdbcTemplate（APP_PERSISTENCE=jdbc）时用库表 sys_account，支持页面增删改；
     * 否则用内存目录（测试/联调），账号来自 app.auth.accounts，同样支持会话内增删改。
     * 口令一律 SHA-256 摘要比对，明文不落库。
     */
    @Bean
    public AuthService.UserDirectory userDirectory(
            @Value("${app.auth.accounts:}") String accountsConfig,
            ObjectProvider<org.springframework.jdbc.core.JdbcTemplate> jdbcProvider) {
        org.springframework.jdbc.core.JdbcTemplate jdbc = jdbcProvider.getIfAvailable();
        if (jdbc != null) {
            return new JdbcUserDirectory(jdbc, accountsConfig);
        }
        return new ConfigurableUserDirectory(accountsConfig);
    }

    /**
     * 账号维护能力：与上面的目录是同一个实例，避免"能读到的账号列表"和"能改的账号列表"不一致。
     *
     * <p>必须标 {@code @Primary}：JdbcUserDirectory / ConfigurableUserDirectory 都同时实现了
     * {@link AuthService.UserDirectory} 与 {@link AccountAdmin}，于是按类型查找 {@code AccountAdmin}
     * 会同时命中 userDirectory 与 accountAdmin 两个 bean（虽然指向同一实例），
     * 造成 AccountController 构造注入 {@code NoUniqueBeanDefinitionException}。
     * 该问题只在 APP_PERSISTENCE=jdbc 且存在 JdbcTemplate 时触发，内存模式的单测覆盖不到，
     * 故由源码构建镜像后的启动验证暴露出来。</p>
     */
    @Bean
    @Primary
    public AccountAdmin accountAdmin(AuthService.UserDirectory directory) {
        if (directory instanceof AccountAdmin) {
            return (AccountAdmin) directory;
        }
        throw new com.njivt.talent.common.exception.BusinessException(
                com.njivt.talent.common.exception.ErrorCode.CONFIG_ERROR,
                "用户目录未实现账号维护能力，无法启用账号管理接口");
    }

    /** 登录失败限流：单实例默认内存；多实例用 Redis（与刷新令牌同一套连接）。 */
    @Bean
    public LoginAttemptLimiter loginAttemptLimiter(
            @Value("${app.auth.login-lock-store:memory}") String storeType,
            @Value("${app.auth.login-max-failures:5}") int maxFailures,
            @Value("${app.auth.login-lock-minutes:15}") int lockMinutes,
            ObjectProvider<StringRedisTemplate> redisTemplateProvider) {
        if ("redis".equalsIgnoreCase(storeType)) {
            return new RedisLoginAttemptLimiter(redisTemplateProvider, maxFailures, lockMinutes);
        }
        return new InMemoryLoginAttemptLimiter(maxFailures, lockMinutes);
    }

    @Bean
    public AuthService authService(JwtTokenService jwt, RefreshTokenStore store,
                                   AuditService audit, AuthService.UserDirectory directory,
                                   LoginAttemptLimiter limiter) {
        return new AuthService(jwt, store, audit, directory, limiter);
    }

    // AuditController / AuthController 由 @RestController 组件扫描注册。
}
