package com.njivt.talent.report.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.njivt.talent.common.log.TraceContext;
import com.njivt.talent.common.response.ApiResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;

import javax.servlet.Filter;
import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.ServletRequest;
import javax.servlet.ServletResponse;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * T-052 / AC-26/27 / OPEN-08：外部 RESTful API 鉴权过滤器。
 * - 开关关闭时全部放行（开发联调）；
 * - 仅放行 plan.md 7.2 已列端点（白名单），未列端点 E403 拒绝；
 * - 已列端点需合法 X-API-Key，否则 E401 结构化错误；
 * - 探针 /health /ready 免鉴权。
 */
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class ApiKeyAuthFilter implements Filter {

    private final ApiKeyAuthProperties props;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final List<AllowedEndpoint> allowlist = new ArrayList<>();

    public ApiKeyAuthFilter(ApiKeyAuthProperties props) {
        this.props = props;
        buildAllowlist();
    }

    /** 白名单：严格对齐 plan.md 7.2 端点 + 探针。 */
    private void buildAllowlist() {
        // 探针（免鉴权）
        allow("GET", "/health", true);
        allow("GET", "/ready", true);
        allow("GET", "/actuator/health", true);

        // plan.md 7.2 已列端点
        allow("POST", "/api/v1/collection/tasks", false);
        allow("POST", "/api/v1/collection/tasks/\\d+/run", false);
        allow("GET", "/api/v1/(enterprises|positions|demands|skills)", false);
        allow("GET", "/api/v1/analytics/(trends|correlation|prediction)", false);
        allow("POST", "/api/v1/tags/extract", false);
        allow("GET", "/api/v1/tags", false);
        allow("PATCH", "/api/v1/tags/\\d+", false);
        allow("POST", "/api/v1/predictions/run", false);
        allow("GET", "/api/v1/predictions", false);
        allow("GET", "/api/v1/predictions/warnings", false);
        allow("POST", "/api/v1/predictions/evaluate", false);
        allow("GET", "/api/v1/courses", false);
        allow("GET", "/api/v1/knowledge-points", false);
        allow("GET", "/api/v1/project-cases", false);
        allow("GET", "/api/v1/curriculum/delivery-check", false);
        allow("POST", "/api/v1/course-updates", false);
        allow("POST", "/api/v1/course-updates/\\d+/approve", false);
        allow("GET", "/api/v1/course-updates", false);
        allow("GET", "/api/v1/adjustments", false);
        allow("POST", "/api/v1/adjustments", false);
        allow("POST", "/api/v1/adjustments/\\d+/confirm", false);
        allow("GET", "/api/v1/adjustments/annual-check", false);
        allow("POST", "/api/v1/reports", false);
        allow("POST", "/api/v1/reports/annual/generate", false);
        allow("GET", "/api/v1/reports", false);
        allow("GET", "/api/v1/reports/\\d+/download", false);
        allow("GET", "/api/v1/reports/annual/\\d+", false);
        allow("POST", "/api/v1/auth/(login|refresh)", false);
        allow("GET", "/api/v1/(users|roles)", false);
        allow("GET", "/api/v1/audit/logs", false);
        allow("POST", "/api/v1/audit/export", false);
        allow("GET", "/api/v1/tasks/\\d+", false);
    }

    private void allow(String method, String pathPattern, boolean publicProbe) {
        allowlist.add(new AllowedEndpoint(method, Pattern.compile("^" + pathPattern + "$"), publicProbe));
    }

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        if (!props.isEnabled()) {
            chain.doFilter(request, response);
            return;
        }
        HttpServletRequest http = (HttpServletRequest) request;
        HttpServletResponse resp = (HttpServletResponse) response;
        String method = http.getMethod();
        String path = http.getRequestURI();

        AllowedEndpoint matched = null;
        for (AllowedEndpoint e : allowlist) {
            if (e.method.equals(method) && e.pattern.matcher(path).matches()) {
                matched = e;
                break;
            }
        }
        if (matched == null) {
            writeError(resp, 403, "E403", "端点未开放: " + method + " " + path);
            return;
        }
        if (matched.publicProbe) {
            chain.doFilter(request, response);
            return;
        }
        String key = http.getHeader("X-API-Key");
        String expected = props.getKey();
        if (key == null || key.trim().isEmpty() || expected == null || expected.isEmpty()
                || !key.equals(expected)) {
            writeError(resp, 401, "E401", "未认证或 API Key 无效");
            return;
        }
        chain.doFilter(request, response);
    }

    private void writeError(HttpServletResponse resp, int status, String code, String message)
            throws IOException {
        resp.setStatus(status);
        resp.setContentType(MediaType.APPLICATION_JSON_VALUE);
        resp.setCharacterEncoding(StandardCharsets.UTF_8.name());
        ApiResponse<?> body = ApiResponse.fail(code, message, TraceContext.get());
        resp.getWriter().write(objectMapper.writeValueAsString(body));
    }

    private static class AllowedEndpoint {
        final String method;
        final Pattern pattern;
        final boolean publicProbe;
        AllowedEndpoint(String method, Pattern pattern, boolean publicProbe) {
            this.method = method;
            this.pattern = pattern;
            this.publicProbe = publicProbe;
        }
    }
}
