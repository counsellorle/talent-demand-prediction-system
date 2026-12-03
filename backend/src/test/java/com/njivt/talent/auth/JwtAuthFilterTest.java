package com.njivt.talent.auth;

import com.njivt.talent.common.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

/**
 * M6 / T-053/055 / AC-31 / ADR-04：JWT 认证过滤器（先证后码）。
 * - 从 Authorization: Bearer <token> 解析角色，注入 request attribute（权威来源）；
 * - 无 token / 非法 token 显式拒绝（E401），不放行；
 * - 令牌禁止进 URL（不从 query 参数取 token）。
 */
class JwtAuthFilterTest {

    private JwtTokenService jwt;
    private JwtAuthFilter filter;

    @BeforeEach
    void setUp() {
        jwt = new JwtTokenService("m6-filter-secret-for-unit-test-32chars", 2, 7);
        filter = new JwtAuthFilter(jwt);
    }

    @Test
    void 合法bearer令牌解析出角色注入请求属性() throws Exception {
        String token = jwt.issueAccessToken("auditor01", Arrays.asList("AUDITOR"));
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/v1/audit/logs");
        req.addHeader("Authorization", "Bearer " + token);
        MockHttpServletResponse resp = new MockHttpServletResponse();
        filter.doFilter(req, resp, new MockFilterChain());

        assertEquals(200, resp.getStatus());
        Object roles = req.getAttribute(JwtAuthFilter.ROLES_ATTRIBUTE);
        assertTrue(roles instanceof java.util.Collection);
        assertTrue(((java.util.Collection<?>) roles).contains("AUDITOR"));
        assertEquals("auditor01", req.getAttribute(JwtAuthFilter.SUBJECT_ATTRIBUTE));
    }

    @Test
    void 无令牌请求被拒绝() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/v1/audit/logs");
        MockHttpServletResponse resp = new MockHttpServletResponse();
        filter.doFilter(req, resp, new MockFilterChain());
        assertEquals(401, resp.getStatus());
        assertTrue(resp.getContentAsString().contains("E401"));
    }

    @Test
    void 非法令牌被拒绝() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/v1/audit/logs");
        req.addHeader("Authorization", "Bearer invalid.token.here");
        MockHttpServletResponse resp = new MockHttpServletResponse();
        filter.doFilter(req, resp, new MockFilterChain());
        assertEquals(401, resp.getStatus());
    }

    @Test
    void url参数携带令牌不被采信() throws Exception {
        String token = jwt.issueAccessToken("attacker", Arrays.asList("AUDITOR"));
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/v1/audit/logs");
        req.setParameter("token", token); // 令牌进 URL 不得被采信（ADR-04）
        MockHttpServletResponse resp = new MockHttpServletResponse();
        filter.doFilter(req, resp, new MockFilterChain());
        assertEquals(401, resp.getStatus(), "令牌不得从 URL 参数读取");
    }

    @Test
    void 非Bearer前缀被拒绝() throws Exception {
        String token = jwt.issueAccessToken("user", Arrays.asList("AUDITOR"));
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/v1/audit/logs");
        req.addHeader("Authorization", "Basic " + token);
        MockHttpServletResponse resp = new MockHttpServletResponse();
        filter.doFilter(req, resp, new MockFilterChain());
        assertEquals(401, resp.getStatus());
    }
}
