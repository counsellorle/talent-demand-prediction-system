package com.njivt.talent.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.njivt.talent.common.exception.BusinessException;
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

/**
 * P0 / AC-31：端点级授权过滤器（位于 JwtAuthFilter 之后，复用其注入的可信角色）。
 *
 * <p>与 JwtAuthFilter 的分工：JwtAuthFilter 只负责"你是谁"（身份 + 角色），
 * 本过滤器负责"你能不能做"（端点 → 权限），两者都不读请求参数里的角色。</p>
 *
 * <p>失败一律显式 403 + 结构化错误，不返回堆栈；未登记端点拒绝而非放行。</p>
 */
public class EndpointPermissionFilter implements Filter {

    private final RbacPolicy rbac;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public EndpointPermissionFilter(RbacPolicy rbac) {
        this.rbac = rbac;
    }

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest http = (HttpServletRequest) request;
        HttpServletResponse resp = (HttpServletResponse) response;

        String path = http.getRequestURI();
        String contextPath = http.getContextPath();
        if (contextPath != null && !contextPath.isEmpty() && path.startsWith(contextPath)) {
            path = path.substring(contextPath.length());
        }
        String method = http.getMethod();

        EndpointAccessPolicy.Decision decision = EndpointAccessPolicy.decide(method, path);
        switch (decision.getKind()) {
            case PUBLIC:
            case CONTROLLER:
                chain.doFilter(request, response);
                return;
            case DENY:
                writeError(resp, "E403", "端点未开放: " + method + " " + path);
                return;
            default:
                break;
        }

        // 外部 API Key 已认证：白名单已限定外部可调端点，无令牌角色可断言
        if (ExternalAuth.isAuthenticated(http)) {
            chain.doFilter(request, response);
            return;
        }

        Role role = RequestRoles.roleOf(http);
        try {
            rbac.assertPermission(role, decision.getPermission());
        } catch (BusinessException e) {
            writeError(resp, e.getErrorCode().getCode(), e.getMessage());
            return;
        }
        chain.doFilter(request, response);
    }

    private void writeError(HttpServletResponse resp, String code, String message) throws IOException {
        resp.setStatus(HttpServletResponse.SC_FORBIDDEN);
        resp.setContentType(MediaType.APPLICATION_JSON_VALUE);
        resp.setCharacterEncoding(StandardCharsets.UTF_8.name());
        resp.getWriter().write(objectMapper.writeValueAsString(
                ApiResponse.fail(code, message, TraceContext.get())));
    }
}
