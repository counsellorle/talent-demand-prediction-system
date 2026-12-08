package com.njivt.talent.auth;

import com.njivt.talent.common.exception.BusinessException;
import com.njivt.talent.common.exception.ErrorCode;
import com.njivt.talent.common.log.TraceContext;
import com.njivt.talent.common.response.ApiResponse;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.List;

/**
 * M6 / T-053/054 / AC-26/27 / plan.md 7.2：认证与用户/角色 API。
 * - POST /api/v1/auth/login    登录（签发 access + refresh）
 * - POST /api/v1/auth/refresh  刷新令牌
 * - GET  /api/v1/users         用户管理（系统管理员）
 * - GET  /api/v1/roles         角色管理（系统管理员/安全管理员）
 */
@RestController
@RequestMapping("/api/v1")
public class AuthController {

    private final AuthService auth;
    private final RbacPolicy rbac;

    public AuthController(AuthService auth, RbacPolicy rbac) {
        this.auth = auth;
        this.rbac = rbac;
    }

    @PostMapping(value = "/auth/login", produces = MediaType.APPLICATION_JSON_VALUE)
    public ApiResponse<?> login(@RequestBody LoginRequest req) {
        if (req == null || req.getUsername() == null || req.getPassword() == null) {
            // P2：抛业务异常，由全局处理器映射为 401（原先返回 HTTP 200 + E400）
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "用户名与口令不能为空");
        }
        AuthService.TokenPair pair = auth.login(req.getUsername(), req.getPassword());
        return ApiResponse.ok(new TokenView(pair.getAccessToken(), pair.getRefreshToken(),
                pair.getExpiresInMs()), TraceContext.get());
    }

    @PostMapping(value = "/auth/refresh", produces = MediaType.APPLICATION_JSON_VALUE)
    public ApiResponse<?> refresh(@RequestBody RefreshRequest req) {
        if (req == null || req.getUsername() == null || req.getRefreshToken() == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "用户名与刷新令牌不能为空");
        }
        AuthService.RefreshedToken token = auth.refresh(req.getUsername(), req.getRefreshToken());
        return ApiResponse.ok(new AccessTokenView(token.getAccessToken(), token.getExpiresInMs()),
                TraceContext.get());
    }

    /** 用户管理：仅系统管理员可见（USER_MANAGE）。角色只认 JWT 注入属性（AC-31）。 */
    @GetMapping("/users")
    public ApiResponse<?> users(javax.servlet.http.HttpServletRequest request) {
        Role role = RequestRoles.roleOf(request);
        rbac.assertPermission(role, Permission.USER_MANAGE);
        // 账号来源为 AUTH_ACCOUNTS（生产可替换为统一认证），只返回用户名/角色/状态，绝不回传口令摘要
        List<java.util.Map<String, Object>> views = new ArrayList<java.util.Map<String, Object>>();
        for (AuthService.AccountView a : auth.listAccounts()) {
            java.util.Map<String, Object> v = new java.util.LinkedHashMap<String, Object>();
            v.put("username", a.getUsername());
            v.put("role", a.getRole() == null ? null : a.getRole().name());
            v.put("roleLabel", a.getRole() == null ? null : a.getRole().getLabel());
            v.put("status", a.getStatus());
            views.add(v);
        }
        return ApiResponse.ok(views, TraceContext.get());
    }

    /** 角色管理：系统管理员或安全管理员可见。 */
    @GetMapping("/roles")
    public ApiResponse<?> roles(javax.servlet.http.HttpServletRequest request) {
        Role role = RequestRoles.roleOf(request);
        if (role != Role.SYSTEM_ADMIN && role != Role.SECURITY_ADMIN) {
            rbac.assertPermission(role, Permission.SECURITY_POLICY_CONFIG);
        }
        List<String> names = new ArrayList<>();
        for (Role r : Role.values()) names.add(r.name() + ":" + r.getLabel());
        return ApiResponse.ok(names, TraceContext.get());
    }

    public static class LoginRequest {
        private String username;
        private String password;
        public String getUsername() { return username; }
        public void setUsername(String v) { username = v; }
        public String getPassword() { return password; }
        public void setPassword(String v) { password = v; }
    }

    public static class RefreshRequest {
        private String username;
        private String refreshToken;
        public String getUsername() { return username; }
        public void setUsername(String v) { username = v; }
        public String getRefreshToken() { return refreshToken; }
        public void setRefreshToken(String v) { refreshToken = v; }
    }

    public static class TokenView {
        private final String accessToken;
        private final String refreshToken;
        private final long expiresInMs;
        public TokenView(String a, String r, long e) {
            this.accessToken = a; this.refreshToken = r; this.expiresInMs = e;
        }
        public String getAccessToken() { return accessToken; }
        public String getRefreshToken() { return refreshToken; }
        public long getExpiresInMs() { return expiresInMs; }
    }

    public static class AccessTokenView {
        private final String accessToken;
        private final long expiresInMs;
        public AccessTokenView(String a, long e) { this.accessToken = a; this.expiresInMs = e; }
        public String getAccessToken() { return accessToken; }
        public long getExpiresInMs() { return expiresInMs; }
    }
}
