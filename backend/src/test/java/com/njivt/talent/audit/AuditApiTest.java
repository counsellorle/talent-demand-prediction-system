package com.njivt.talent.audit;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.njivt.talent.auth.Permission;
import com.njivt.talent.auth.RbacPolicy;
import com.njivt.talent.auth.Role;
import com.njivt.talent.common.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * M6 / T-058 / AC-25：审计 API 契约（先证后码）。
 * - GET /api/v1/audit/logs 审计员可查全量日志；
 * - POST /api/v1/audit/export 导出报表；
 * - 审计员仅只读：尝试修改（写权限）被 E403 拒绝（由 RBAC 层强制，见 RbacPolicyTest）。
 */
class AuditApiTest {

    private MockMvc mvc;
    private AuditService service;
    private final ObjectMapper mapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        service = new AuditService();
        service.record("user-01", "AUTH_LOGIN", "登录成功", "success");
        AuditController controller = new AuditController(service, new RbacPolicy());
        mvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new com.njivt.talent.common.web.GlobalExceptionHandler())
                .build();
    }

    @Test
    void ac25_审计员可查全量日志() throws Exception {
        mvc.perform(get("/api/v1/audit/logs")
                        .requestAttr(com.njivt.talent.auth.JwtAuthFilter.ROLES_ATTRIBUTE,
                                java.util.Collections.singletonList("AUDITOR"))
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.length()").value(1));
    }

    @Test
    void ac25_非审计角色查日志被拒绝() throws Exception {
        mvc.perform(get("/api/v1/audit/logs")
                        .requestAttr(com.njivt.talent.auth.JwtAuthFilter.ROLES_ATTRIBUTE,
                                java.util.Collections.singletonList("TEACHER"))
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.code").value("E403"));
    }

    @Test
    void ac25_审计员可导出报表() throws Exception {
        mvc.perform(post("/api/v1/audit/export")
                        .requestAttr(com.njivt.talent.auth.JwtAuthFilter.ROLES_ATTRIBUTE,
                                java.util.Collections.singletonList("AUDITOR"))
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("AUTH_LOGIN")));
    }

    /** P0 回归：审计角色同样不能靠 ?role= 伪造（AC-31）。 */
    @Test
    void ac25_审计角色不可通过请求参数伪造() throws Exception {
        mvc.perform(get("/api/v1/audit/logs").param("role", "AUDITOR"))
                .andExpect(jsonPath("$.code").value("E403"));
    }

    @Test
    void ac25_审计员导出亦只读不可改数据() {
        RbacPolicy policy = new RbacPolicy();
        // 即使审计员发导出请求，也不得获得任何写权限
        for (Permission p : Permission.values()) {
            if (p.isWrite()) assertFalse(policy.hasPermission(Role.AUDITOR, p));
        }
    }
}
