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
    }

    private final JwtTokenService jwt;
    private final RefreshTokenStore refreshStore;
    private final AuditService audit;
    private final UserDirectory directory;

    public AuthService(JwtTokenService jwt, RefreshTokenStore refreshStore,
                       AuditService audit, UserDirectory directory) {
        this.jwt = jwt;
        this.refreshStore = refreshStore;
        this.audit = audit;
        this.directory = directory;
    }

    /** 登录：校验凭证，签发双令牌。 */
    public TokenPair login(String username, String password) {
        if (username == null || username.trim().isEmpty()
                || password == null || password.isEmpty()) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "用户名或口令不能为空");
        }
        if (!directory.verify(username, password)) {
            audit.record(username, "AUTH_LOGIN", "登录失败：凭证错误", "failure");
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "用户名或口令错误");
        }
        Role role = directory.roleOf(username);
        String access = jwt.issueAccessToken(username,
                Collections.singletonList(role == null ? Role.TEACHER.name() : role.name()));
        String refresh = jwt.issueRefreshToken();
        refreshStore.save(username, refresh, jwt.getRefreshTtlDays());
        audit.record(username, "AUTH_LOGIN", "登录成功 password=" + maskPassword(password), "success");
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

    private static String maskPassword(String password) {
        if (password == null || password.length() <= 2) return "***";
        return password.substring(0, 1) + "***" + password.substring(password.length() - 1);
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
