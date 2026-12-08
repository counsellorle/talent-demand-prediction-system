package com.njivt.talent.report;

import com.njivt.talent.auth.ExternalAuth;
import com.njivt.talent.report.auth.ApiKeyAuthFilter;
import com.njivt.talent.report.auth.ApiKeyAuthProperties;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.*;

/**
 * M5 / T-052 / AC-26/27（P1 修订）：外部 API 鉴权语义。
 *
 * <p>修复前：过滤器独占「默认拒绝」口径——开启后不在白名单的端点一律 403，
 * 而浏览器端调的 /overview、/accounts、/ai/** 都不在白名单，一开就全站挂；
 * 同时白名单要求浏览器随身带 X-API-Key，等于把密钥公开给所有访客。</p>
 *
 * <p>修订后：API Key 是<b>可选的外部凭据</b>，与 JWT 并存（OR 语义）：</p>
 * <ul>
 *   <li>不带 X-API-Key → 不在这里拦，交给 JwtAuthFilter + 端点策略（浏览器路径不受影响）；</li>
 *   <li>带正确 Key → 仅放行 plan.md 7.2 清单内的端点，并打外部认证标记；</li>
 *   <li>带错误 Key → 401（不允许用错 Key 蒙混过关）；</li>
 *   <li>开关打开但未配置 Key → 外部调用显式禁用（401），浏览器路径照旧；</li>
 *   <li>三员域（账号/角色/审计）不对外部 API 开放。</li>
 * </ul>
 */
class ApiKeyAuthFilterTest {

    private MockHttpServletResponse invoke(ApiKeyAuthProperties props,
                                           String method, String uri, String apiKey) throws Exception {
        return invoke(props, method, uri, apiKey, null);
    }

    private MockHttpServletResponse invoke(ApiKeyAuthProperties props, String method, String uri,
                                           String apiKey, MockHttpServletRequest reusable) throws Exception {
        ApiKeyAuthFilter filter = new ApiKeyAuthFilter(props);
        MockHttpServletRequest req = reusable != null ? reusable : new MockHttpServletRequest(method, uri);
        if (apiKey != null) req.addHeader("X-API-Key", apiKey);
        MockHttpServletResponse resp = new MockHttpServletResponse();
        filter.doFilter(req, resp, new MockFilterChain());
        return resp;
    }

    private ApiKeyAuthProperties props(boolean enabled, String key) {
        ApiKeyAuthProperties p = new ApiKeyAuthProperties();
        p.setEnabled(enabled);
        p.setKey(key);
        return p;
    }

    @Test
    void ac26_合法Key调用清单内端点放行并打外部认证标记() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/v1/courses");
        MockHttpServletResponse resp = invoke(props(true, "valid-key"), "GET", "/api/v1/courses",
                "valid-key", req);
        assertEquals(200, resp.getStatus());
        assertEquals(Boolean.TRUE, req.getAttribute(ExternalAuth.ATTRIBUTE),
                "外部认证标记供 JWT/端点策略放行");
    }

    @Test
    void ac27_错误key返回E401() throws Exception {
        MockHttpServletResponse resp = invoke(props(true, "valid-key"),
                "POST", "/api/v1/reports", "wrong-key");
        assertEquals(401, resp.getStatus());
        assertTrue(resp.getContentAsString().contains("E401"));
        assertTrue(resp.getContentType().contains("application/json"));
    }

    @Test
    void 不带Key时交给JWT与端点策略不在此拦截() throws Exception {
        // 浏览器端点：修复前会 403 全站挂，现在必须放行到下一层
        assertEquals(200, invoke(props(true, "valid-key"),
                "GET", "/api/v1/overview/summary", null).getStatus());
        assertEquals(200, invoke(props(true, "valid-key"),
                "GET", "/api/v1/accounts", null).getStatus());
        assertEquals(200, invoke(props(true, "valid-key"),
                "GET", "/api/v1/ai/providers", null).getStatus());
    }

    @Test
    void 未列端点仅在带Key时拒绝() throws Exception {
        MockHttpServletResponse resp = invoke(props(true, "valid-key"),
                "GET", "/api/v1/internal-secret", "valid-key");
        assertEquals(403, resp.getStatus(), "带合法 Key 也只能访问清单内端点");
        assertTrue(resp.getContentAsString().contains("E403"));
    }

    @Test
    void 三员域不对外部API开放() throws Exception {
        for (String uri : new String[]{"/api/v1/users", "/api/v1/roles",
                "/api/v1/audit/logs", "/api/v1/accounts"}) {
            MockHttpServletResponse resp = invoke(props(true, "valid-key"), "GET", uri, "valid-key");
            assertEquals(403, resp.getStatus(), "外部 API 不应触达三员域：" + uri);
        }
    }

    @Test
    void 开启但未配置Key时外部调用显式禁用() throws Exception {
        MockHttpServletResponse resp = invoke(props(true, ""), "GET", "/api/v1/courses", "any-key");
        assertEquals(401, resp.getStatus(), "未配 Key 时不能放行任意 Key");
        assertTrue(resp.getContentAsString().contains("E401"));
    }

    @Test
    void 开启但未配置Key时浏览器路径仍可用() throws Exception {
        assertEquals(200, invoke(props(true, ""), "GET", "/api/v1/overview/summary", null).getStatus());
    }

    @Test
    void 健康探针端点无需鉴权() throws Exception {
        assertEquals(200, invoke(props(true, "valid-key"), "GET", "/health", null).getStatus());
        assertEquals(200, invoke(props(true, "valid-key"), "GET", "/ready", null).getStatus());
    }

    @Test
    void 开关关闭时全部放行() throws Exception {
        assertEquals(200, invoke(props(false, "valid-key"),
                "GET", "/api/v1/anything", null).getStatus(), "鉴权关闭时不应阻断联调");
        assertEquals(200, invoke(props(false, "valid-key"),
                "GET", "/api/v1/anything", "wrong").getStatus());
    }

    @Test
    void 已列端点含路径参数时放行() throws Exception {
        assertEquals(200, invoke(props(true, "valid-key"),
                "GET", "/api/v1/reports/12/download", "valid-key").getStatus());
        assertEquals(200, invoke(props(true, "valid-key"),
                "GET", "/api/v1/tasks/3", "valid-key").getStatus());
    }
}
