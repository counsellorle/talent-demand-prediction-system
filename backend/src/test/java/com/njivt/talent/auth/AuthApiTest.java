package com.njivt.talent.auth;

import com.njivt.talent.audit.AuditService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * M6 / T-053/054 / AC-26/27：认证 HTTP 端点契约（先证后码）。
 * POST /api/v1/auth/login、POST /api/v1/auth/refresh、GET /api/v1/users、GET /api/v1/roles。
 */
class AuthApiTest {

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        JwtTokenService jwt = new JwtTokenService("m6-http-secret-for-unit-test-32chars-min", 2, 7);
        RefreshTokenStore store = new InMemoryRefreshTokenStore();
        AuditService audit = new AuditService();
        AuthService.UserDirectory dir = new AuthService.UserDirectory() {
            public boolean verify(String u, String p) { return "admin".equals(u) && "pwd123".equals(p); }
            public Role roleOf(String u) { return Role.SYSTEM_ADMIN; }
            @Override
            public java.util.List<AuthService.AccountView> listAccounts() {
                return java.util.Collections.singletonList(
                        new AuthService.AccountView("admin", Role.SYSTEM_ADMIN, "ENABLED"));
            }
        };
        AuthService auth = new AuthService(jwt, store, audit, dir);
        AuthController controller = new AuthController(auth, new RbacPolicy());
        mvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new com.njivt.talent.common.web.GlobalExceptionHandler())
                .build();
    }

    @Test
    void 登录成功返回access与refresh令牌() throws Exception {
        mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"pwd123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.data.refreshToken").isNotEmpty());
    }

    @Test
    void 密码错误返回E401() throws Exception {
        mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"wrong\"}"))
                .andExpect(jsonPath("$.code").value("E401"));
    }

    @Test
    void 用户与角色查询按RBAC授权() throws Exception {
        mvc.perform(get("/api/v1/users")
                        .requestAttr(JwtAuthFilter.ROLES_ATTRIBUTE, java.util.Collections.singletonList("SYSTEM_ADMIN")))
                .andExpect(jsonPath("$.code").value("0"));
        mvc.perform(get("/api/v1/roles")
                        .requestAttr(JwtAuthFilter.ROLES_ATTRIBUTE, java.util.Collections.singletonList("AUDITOR")))
                .andExpect(jsonPath("$.code").value("E403"));
    }

    /** P0 回归：角色只认 JWT 注入属性，?role= 不能再伪造（AC-31）。 */
    @Test
    void 角色不能通过请求参数伪造() throws Exception {
        mvc.perform(get("/api/v1/users").param("role", "SYSTEM_ADMIN"))
                .andExpect(jsonPath("$.code").value("E403"));
        mvc.perform(get("/api/v1/roles").param("role", "SECURITY_ADMIN"))
                .andExpect(jsonPath("$.code").value("E403"));
    }

    @Test
    void 用户列表返回脱敏账号且不含口令() throws Exception {
        mvc.perform(get("/api/v1/users")
                        .requestAttr(JwtAuthFilter.ROLES_ATTRIBUTE, java.util.Collections.singletonList("SYSTEM_ADMIN")))
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data[0].username").value("admin"))
                .andExpect(jsonPath("$.data[0].role").value("SYSTEM_ADMIN"))
                .andExpect(jsonPath("$.data[0].roleLabel").value("系统管理员"))
                .andExpect(jsonPath("$.data[0].status").value("ENABLED"))
                .andExpect(jsonPath("$.data[0].password").doesNotExist())
                .andExpect(jsonPath("$.data[0].passwordHash").doesNotExist());
    }
}
