package com.njivt.talent.auth;

import com.njivt.talent.audit.AuditService;
import com.njivt.talent.common.exception.BusinessException;
import com.njivt.talent.common.exception.ErrorCode;

import java.util.Collections;

/**
 * M6 / T-053/054 / AC-23/27 / ADR-04：认证编排服务。
 * - login：凭证校验 → 签发 access(2h) + refresh(7d, 存 Redis/内存) → 写审计；
 * - refresh：校验刷新令牌 → 换发新 access；失效显式拒绝并要求重新登录；
 * - 令牌不入 localStorage/URL（由前端按 ADR-04 用内存存储）。
 */
public class AuthService {

    /** 用户凭证目录（生产由数据库/统一认证实现，测试用内存）。 */
    public interface UserDirectory {
        boolean verify(String username, String password);
        Role roleOf(String username);

        /**
         * 账号清单（只读、脱敏）：供系统管理员查看账号与角色。
         * 默认空清单，测试替身无需实现；不在清单中暴露任何口令或摘要。
         */
        default java.util.List<AccountView> listAccounts() {
            return Collections.emptyList();
        }
    }

    /** 账号视图：仅用户名、角色与状态，不含口令/摘要（AC-25 脱敏原则）。 */
    public static class AccountView {
        private final String username;
        private final Role role;
        private final String status;

        public AccountView(String username, Role role, String status) {
            this.username = username;
            this.role = role;
            this.status = status;
        }

        public String getUsername() { return username; }
        public Role getRole() { return role; }
        public String getStatus() { return status; }
    }

    /** 账号清单（脱敏） */
    public java.util.List<AccountView> listAccounts() {
        return directory.listAccounts();
    }

    private final JwtTokenService jwt;
    private final RefreshTokenStore refreshStore;
    private final AuditService audit;
    private final UserDirectory directory;
    private final LoginAttemptLimiter limiter;

    /** 兼容既有装配/测试：默认 5 次失败锁 15 分钟，内存实现。 */
    public AuthService(JwtTokenService jwt, RefreshTokenStore refreshStore,
                       AuditService audit, UserDirectory directory) {
        this(jwt, refreshStore, audit, directory, new InMemoryLoginAttemptLimiter(5, 15));
    }

    public AuthService(JwtTokenService jwt, RefreshTokenStore refreshStore,
                       AuditService audit, UserDirectory directory,
                       LoginAttemptLimiter limiter) {
        this.jwt = jwt;
        this.refreshStore = refreshStore;
        this.audit = audit;
        this.directory = directory;
        this.limiter = limiter;
    }

    /** 登录：校验凭证，签发双令牌。 */
    public TokenPair login(String username, String password) {
        if (username == null || username.trim().isEmpty()
                || password == null || password.isEmpty()) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "用户名或口令不能为空");
        }
        // P2：锁定期间不做口令比对，直接拒绝（避免继续消耗 KDF 计算，也避免爆破）
        if (limiter.isLocked(username)) {
            audit.record(username, "AUTH_LOGIN", "登录被拒绝：失败次数过多（账号锁定中）", "failure");
            throw new BusinessException(ErrorCode.UNAUTHORIZED,
                    "登录失败次数过多，账号已临时锁定，请稍后再试");
        }
        if (!directory.verify(username, password)) {
            limiter.recordFailure(username);
            audit.record(username, "AUTH_LOGIN", "登录失败：凭证错误", "failure");
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "用户名或口令错误");
        }
        limiter.reset(username);
        Role role = directory.roleOf(username);
        String access = jwt.issueAccessToken(username,
                Collections.singletonList(role == null ? Role.TEACHER.name() : role.name()));
        String refresh = jwt.issueRefreshToken();
        refreshStore.save(username, refresh, jwt.getRefreshTtlDays());
        if (directory instanceof AccountAdmin) {
            // 记录最近登录时间（辅助信息，失败不影响登录）
            ((AccountAdmin) directory).touchLogin(username);
        }
        // P1：口令不进入审计调用链（连掩码片段都不留，审计只记"谁在何时登录成功"）
        audit.record(username, "AUTH_LOGIN", "登录成功", "success");
        return new TokenPair(access, refresh, accessTtlMs());
    }

    /** 刷新：校验刷新令牌，换发新访问令牌。 */
    public RefreshedToken refresh(String username, String refreshToken) {
        if (username == null || !refreshStore.isValid(username, refreshToken)) {
            audit.record(username, "AUTH_REFRESH", "刷新令牌失效", "failure");
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "刷新令牌无效或已失效，请重新登录");
        }
        Role role = directory.roleOf(username);
        String access = jwt.issueAccessToken(username,
                Collections.singletonList(role == null ? Role.TEACHER.name() : role.name()));
        audit.record(username, "AUTH_REFRESH", "刷新访问令牌", "success");
        return new RefreshedToken(access, accessTtlMs());
    }

    /** 登出：失效刷新令牌。 */
    public void logout(String username) {
        refreshStore.revoke(username);
        audit.record(username, "AUTH_LOGOUT", "登出", "success");
    }

    private long accessTtlMs() {
        return jwt.getAccessTtlMs();
    }


    /** 登录令牌对。 */
    public static class TokenPair {
        private final String accessToken;
        private final String refreshToken;
        private final long expiresInMs;
        public TokenPair(String accessToken, String refreshToken, long expiresInMs) {
            this.accessToken = accessToken;
            this.refreshToken = refreshToken;
            this.expiresInMs = expiresInMs;
        }
        public String getAccessToken() { return accessToken; }
        public String getRefreshToken() { return refreshToken; }
        public long getExpiresInMs() { return expiresInMs; }
    }

    /** 刷新结果。 */
    public static class RefreshedToken {
        private final String accessToken;
        private final long expiresInMs;
        public RefreshedToken(String accessToken, long expiresInMs) {
            this.accessToken = accessToken;
            this.expiresInMs = expiresInMs;
        }
        public String getAccessToken() { return accessToken; }
        public long getExpiresInMs() { return expiresInMs; }
    }
}
