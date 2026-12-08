package com.njivt.talent.auth;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.*;

/**
 * P1（AC-26/27 + AC-31）：API Key 外部调用与 JWT / 端点策略的联动（先证后码）。
 *
 * <p>外部系统用 X-API-Key 认证，浏览器用 Bearer 令牌，两者是 OR 关系：
 * API Key 校验通过后必须能让后续两关（JWT 认证、端点授权）认可这次外部认证，
 * 否则 AC-26「外部系统获得授权后可调用」在完整链路里仍然不成立。</p>
 */
class ExternalAuthInteropTest {

    private final JwtAuthFilter jwt = new JwtAuthFilter(
            new JwtTokenService("test-secret-key-0123456789abcdef0123456789", 2, 7));
    private final EndpointPermissionFilter endpointFilter = new EndpointPermissionFilter(new RbacPolicy());

    @Test
    void 外部认证标记让JWT过滤器放行无Bearer请求() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/v1/courses");
        req.setAttribute(ExternalAuth.ATTRIBUTE, Boolean.TRUE);
        MockHttpServletResponse resp = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        jwt.doFilter(req, resp, chain);

        assertEquals(200, resp.getStatus(), "外部认证成立时不应再要求 Bearer 令牌");
        assertNotNull(chain.getRequest());
    }

    @Test
    void 无外部认证且无令牌仍拒绝() throws Exception {
        MockHttpServletResponse resp = new MockHttpServletResponse();
        jwt.doFilter(new MockHttpServletRequest("GET", "/api/v1/courses"), resp, new MockFilterChain());
        assertEquals(401, resp.getStatus(), "浏览器路径缺令牌必须显式 401");
    }

    @Test
    void 外部认证标记让端点策略跳过角色断言() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/v1/reports");
        req.setAttribute(ExternalAuth.ATTRIBUTE, Boolean.TRUE);
        MockHttpServletResponse resp = new MockHttpServletResponse();

        endpointFilter.doFilter(req, resp, new MockFilterChain());

        assertEquals(200, resp.getStatus(),
                "白名单已限定外部可调端点，不再依赖令牌角色（外部系统没有角色）");
    }

    @Test
    void 外部认证不放宽端点策略的未登记拒绝() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/v1/whatever");
        req.setAttribute(ExternalAuth.ATTRIBUTE, Boolean.TRUE);
        MockHttpServletResponse resp = new MockHttpServletResponse();

        endpointFilter.doFilter(req, resp, new MockFilterChain());

        assertEquals(403, resp.getStatus(), "外部认证不能把未登记端点变成可达");
    }

    @Test
    void 外部认证标记不可由请求头伪造() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/v1/courses");
        req.addHeader(ExternalAuth.ATTRIBUTE, "true");
        req.addHeader("auth.api-key", "true");
        MockHttpServletResponse resp = new MockHttpServletResponse();

        jwt.doFilter(req, resp, new MockFilterChain());

        assertEquals(401, resp.getStatus(), "标记只能由过滤器写入 request attribute，不能来自请求头");
    }
}
