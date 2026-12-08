package com.njivt.talent.report.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.njivt.talent.auth.ExternalAuth;
import com.njivt.talent.common.log.TraceContext;
import com.njivt.talent.common.response.ApiResponse;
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
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * T-052 / AC-26/27 / OPEN-08（P1 修订）：外部 RESTful API 鉴权过滤器。
 *
 * <p><b>语义：API Key 是可选的外部凭据，与 JWT 并存（OR）。</b></p>
 * <ul>
 *   <li>开关关闭 → 全部放行（联调）；</li>
 *   <li>不带 {@code X-API-Key} → 不在此拦截，交给 JWT + 端点策略（浏览器路径不受影响）；</li>
 *   <li>带正确 Key → 仅 plan.md 7.2 清单内端点可用，写入 {@link ExternalAuth#ATTRIBUTE} 供后续两关放行；</li>
 *   <li>带错误 Key → 401，不允许用错 Key 蒙混；</li>
 *   <li>开关打开但未配置 Key → 外部调用显式禁用（401），浏览器路径照旧；</li>
 *   <li>三员域（账号/角色/审计）不在清单内，外部 API 触达即 403。</li>
 * </ul>
 *
 * <p>修复前的口径是「默认拒绝」：不在白名单一律 403，且要求浏览器随身带密钥，
 * 一开就全站 403 + 密钥进前端 bundle。这里有两点是硬约束：</p>
 * <ol>
 *   <li>未带 Key 不能拒——否则浏览器（只带 Bearer）会被误杀；</li>
 *   <li>密钥只应存在于调用方（服务端/脚本），不得编进前端。</li>
 * </ol>
 */
public class ApiKeyAuthFilter implements Filter {

    private final ApiKeyAuthProperties props;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final List<AllowedEndpoint> allowlist = new ArrayList<AllowedEndpoint>();

    public ApiKeyAuthFilter(ApiKeyAuthProperties props) {
        this.props = props;
        buildAllowlist();
    }

    /** 白名单：严格对齐 plan.md 7.2 端点清单（不含三员域）。 */
    private void buildAllowlist() {
        allow("POST", "/api/v1/collection/tasks");
        allow("POST", "/api/v1/collection/tasks/\\d+/run");
        allow("GET", "/api/v1/(enterprises|positions|demands|skills)");
        allow("GET", "/api/v1/analytics/(trends|correlation|prediction)");
        allow("POST", "/api/v1/tags/extract");
        allow("GET", "/api/v1/tags");
        allow("PATCH", "/api/v1/tags/\\d+");
        allow("POST", "/api/v1/predictions/run");
        allow("GET", "/api/v1/predictions");
        allow("GET", "/api/v1/predictions/warnings");
        allow("POST", "/api/v1/predictions/evaluate");
        allow("GET", "/api/v1/courses");
        allow("GET", "/api/v1/knowledge-points");
        allow("GET", "/api/v1/project-cases");
        allow("GET", "/api/v1/curriculum/delivery-check");
        allow("POST", "/api/v1/course-updates");
        allow("POST", "/api/v1/course-updates/\\d+/approve");
        allow("GET", "/api/v1/course-updates");
        allow("GET", "/api/v1/adjustments");
        allow("POST", "/api/v1/adjustments");
        allow("POST", "/api/v1/adjustments/\\d+/confirm");
        allow("GET", "/api/v1/adjustments/annual-check");
        allow("POST", "/api/v1/reports");
        allow("POST", "/api/v1/reports/annual/generate");
        allow("GET", "/api/v1/reports");
        allow("GET", "/api/v1/reports/\\d+/download");
        allow("GET", "/api/v1/reports/annual/\\d+");
        allow("GET", "/api/v1/tasks/\\d+");
    }

    private void allow(String method, String pathPattern) {
        allowlist.add(new AllowedEndpoint(method, Pattern.compile("^" + pathPattern + "$")));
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

        String key = http.getHeader("X-API-Key");
        if (key == null || key.trim().isEmpty()) {
            // 未携带外部凭据：浏览器路径，交给 JwtAuthFilter + EndpointPermissionFilter
            chain.doFilter(request, response);
            return;
        }

        String expected = props.getKey();
        if (expected == null || expected.trim().isEmpty()) {
            writeError(resp, 401, "E401", "外部 API 未配置密钥，外部调用已禁用");
            return;
        }
        if (!constantTimeEquals(key.trim(), expected.trim())) {
            writeError(resp, 401, "E401", "未认证或 API Key 无效");
            return;
        }
        if (!allowed(http.getMethod(), http.getRequestURI())) {
            writeError(resp, 403, "E403", "端点未对外部 API 开放: " + http.getMethod() + " " + http.getRequestURI());
            return;
        }
        http.setAttribute(ExternalAuth.ATTRIBUTE, Boolean.TRUE);
        chain.doFilter(request, response);
    }

    private boolean allowed(String method, String path) {
        for (AllowedEndpoint e : allowlist) {
            if (e.method.equals(method) && e.pattern.matcher(path).matches()) {
                return true;
            }
        }
        return false;
    }

    /** 定长比较，避免用响应时间逐字节猜密钥。 */
    private static boolean constantTimeEquals(String a, String b) {
        return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8),
                b.getBytes(StandardCharsets.UTF_8));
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

        AllowedEndpoint(String method, Pattern pattern) {
            this.method = method;
            this.pattern = pattern;
        }
    }
}
