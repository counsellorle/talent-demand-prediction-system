package com.njivt.talent.report;

import com.njivt.talent.report.auth.ApiKeyAuthFilter;
import com.njivt.talent.report.auth.ApiKeyAuthProperties;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.*;

/**
 * M5 / T-052 / AC-26/27：RESTful API 鉴权测试（先证后码）。
 * - AC-26 授权调用（合法 API Key + plan.md 已列端点）放行；
 * - AC-27 未授权/错误 Key 返回 E401 结构化错误；
 * - 未列端点（如 /api/v1/secret）拒绝，不对外提供；
 * - 开关关闭时全部放行（开发联调）。
 */
class ApiKeyAuthFilterTest {

    private MockHttpServletResponse invoke(ApiKeyAuthProperties props,
                                           String method, String uri, String apiKey) throws Exception {
        ApiKeyAuthFilter filter = new ApiKeyAuthFilter(props);
        MockHttpServletRequest req = new MockHttpServletRequest(method, uri);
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
    void ac26_授权调用已列端点放行() throws Exception {
        MockHttpServletResponse resp = invoke(props(true, "valid-key"),
                "GET", "/api/v1/courses", "valid-key");
        assertEquals(200, resp.getStatus());
        assertEquals("", resp.getContentAsString());
    }

    @Test
    void ac27_未授权调用返回E401结构化错误() throws Exception {
        MockHttpServletResponse resp = invoke(props(true, "valid-key"),
                "GET", "/api/v1/courses", null);
        assertEquals(401, resp.getStatus());
        assertTrue(resp.getContentAsString().contains("E401"), "应返回 E401 错误码");
        assertTrue(resp.getContentType().contains("application/json"));
    }

    @Test
    void ac27_错误key返回E401() throws Exception {
        MockHttpServletResponse resp = invoke(props(true, "valid-key"),
                "POST", "/api/v1/reports", "wrong-key");
        assertEquals(401, resp.getStatus());
        assertTrue(resp.getContentAsString().contains("E401"));
    }

    @Test
    void 未列端点被拒绝() throws Exception {
        MockHttpServletResponse resp = invoke(props(true, "valid-key"),
                "GET", "/api/v1/internal-secret", "valid-key");
        assertEquals(403, resp.getStatus(), "未列端点应被拒绝");
        assertTrue(resp.getContentAsString().contains("E403"));
    }

    @Test
    void 健康探针端点无需鉴权() throws Exception {
        MockHttpServletResponse resp = invoke(props(true, "valid-key"), "GET", "/health", null);
        assertEquals(200, resp.getStatus());
        resp = invoke(props(true, "valid-key"), "GET", "/ready", null);
        assertEquals(200, resp.getStatus());
    }

    @Test
    void 开关关闭时全部放行() throws Exception {
        MockHttpServletResponse resp = invoke(props(false, "valid-key"),
                "GET", "/api/v1/anything", null);
        assertEquals(200, resp.getStatus(), "鉴权关闭时不应阻断联调");
    }

    @Test
    void 已列端点含路径参数时放行() throws Exception {
        MockHttpServletResponse resp = invoke(props(true, "valid-key"),
                "GET", "/api/v1/reports/12/download", "valid-key");
        assertEquals(200, resp.getStatus());
        resp = invoke(props(true, "valid-key"), "GET", "/api/v1/tasks/3", "valid-key");
        assertEquals(200, resp.getStatus());
    }
}
