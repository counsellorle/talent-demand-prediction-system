package com.njivt.talent.auth;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import javax.servlet.ServletRequest;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.*;

/**
 * P0（AC-31）：端点授权过滤器行为（先证后码）。
 *
 * 前提：本过滤器只在 JWT 过滤器开启时注册，因此「无角色属性」等价于「未认证」，
 * 一律拒绝，绝不回退到请求参数里的角色。
 */
class EndpointPermissionFilterTest {

    private EndpointPermissionFilter filter;

    @BeforeEach
    void setUp() {
        filter = new EndpointPermissionFilter(new RbacPolicy());
    }

    private MockHttpServletResponse run(String method, String path, String... roles) throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest(method, path);
        if (roles.length > 0) {
            req.setAttribute(JwtAuthFilter.ROLES_ATTRIBUTE, java.util.Arrays.asList(roles));
        }
        MockHttpServletResponse resp = new MockHttpServletResponse();
        filter.doFilter(req, resp, new MockFilterChain());
        return resp;
    }

    @Test
    void 无角色属性一律拒绝() throws Exception {
        MockHttpServletResponse resp = run("POST", "/api/v1/courses");
        assertEquals(403, resp.getStatus());
        assertTrue(resp.getContentAsString(java.nio.charset.StandardCharsets.UTF_8).contains("E403"));
    }

    @Test
    void 教师不能新增课程() throws Exception {
        assertEquals(403, run("POST", "/api/v1/courses", "TEACHER").getStatus());
    }

    @Test
    void 专业负责人可以新增课程() throws Exception {
        assertEquals(200, run("POST", "/api/v1/courses", "PROFESSIONAL_LEAD").getStatus());
    }

    @Test
    void 系统管理员不能查看业务概览() throws Exception {
        assertEquals(403, run("GET", "/api/v1/overview/summary", "SYSTEM_ADMIN").getStatus());
    }

    @Test
    void 数据分析员可以导入数据与查看概览() throws Exception {
        assertEquals(200, run("POST", "/api/v1/collection/import", "DATA_ANALYST").getStatus());
        assertEquals(200, run("GET", "/api/v1/overview/summary", "DATA_ANALYST").getStatus());
    }

    @Test
    void 审计员不能提交课程更新建议() throws Exception {
        assertEquals(403, run("POST", "/api/v1/course-updates", "AUDITOR").getStatus());
    }

    @Test
    void 登录与刷新不需要角色() throws Exception {
        assertEquals(200, run("POST", "/api/v1/auth/login").getStatus());
        assertEquals(200, run("POST", "/api/v1/auth/refresh").getStatus());
    }

    @Test
    void 三员域端点放行给控制器校验() throws Exception {
        assertEquals(200, run("GET", "/api/v1/accounts").getStatus());
        assertEquals(200, run("GET", "/api/v1/audit/logs").getStatus());
    }

    @Test
    void 未登记端点拒绝而不是放行() throws Exception {
        assertEquals(403, run("GET", "/api/v1/whatever", "SYSTEM_ADMIN").getStatus());
    }

    @Test
    void 拒绝响应不泄漏内部细节() throws Exception {
        MockHttpServletResponse resp = run("POST", "/api/v1/courses", "TEACHER");
        String body = resp.getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(body.contains("职责边界") || body.contains("无权限"), body);
        assertFalse(body.toLowerCase().contains("exception"), body);
    }

    /** 保证过滤器不吞请求：放行时链路必须被执行（用哨兵 ServletRequest 包装验证）。 */
    @Test
    void 放行时继续执行后续链路() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/v1/tags");
        req.setAttribute(JwtAuthFilter.ROLES_ATTRIBUTE, Collections.singletonList("TEACHER"));
        MockFilterChain chain = new MockFilterChain();
        filter.doFilter(req, new MockHttpServletResponse(), chain);
        assertNotNull(chain.getRequest());
        assertTrue(chain.getRequest() instanceof ServletRequest);
    }
}
