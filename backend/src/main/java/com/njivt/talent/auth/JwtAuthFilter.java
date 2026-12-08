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
import java.util.ArrayList;
import java.util.List;

/**
 * M6 / T-053/055 / AC-31 / ADR-04：JWT 认证过滤器。
 *
 * - 权威角色来源：从 Authorization: Bearer <token> 解析，注入 request attribute；
 * - 无令牌/非法令牌显式 E401，不放行（失败显式）；
 * - 令牌禁止进 URL：不从 query 参数读取（ADR-04）；
 * - 探针 /health /ready 与登录/刷新端点免鉴权（否则无法登录）。
 *
 * 注：本过滤器不自行做功能权限判定（RBAC 由 Controller/策略层按注入角色执行），
 *     仅负责身份与角色的可信传递，避免角色从请求参数伪造（AC-31）。
 */
public class JwtAuthFilter implements Filter {

    public static final String ROLES_ATTRIBUTE = "auth.roles";
    public static final String SUBJECT_ATTRIBUTE = "auth.subject";

    private final JwtTokenService jwt;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public JwtAuthFilter(JwtTokenService jwt) {
        this.jwt = jwt;
    }

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest http = (HttpServletRequest) request;
        HttpServletResponse resp = (HttpServletResponse) response;

        if (isPublic(http)) {
            chain.doFilter(request, response);
            return;
        }
        // 外部 API Key 已认证（ApiKeyAuthFilter 写入）：不再要求 Bearer 令牌
        if (ExternalAuth.isAuthenticated(http)) {
            chain.doFilter(request, response);
            return;
        }

        String header = http.getHeader("Authorization");
        if (header == null || !header.startsWith("Bearer ")) {
            writeError(resp, 401, "E401", "未认证：缺少 Bearer 访问令牌");
            return;
        }
        String token = header.substring("Bearer ".length()).trim();
        try {
            JwtTokenService.AccessTokenClaims claims = jwt.parseAccessToken(token);
            http.setAttribute(ROLES_ATTRIBUTE, new ArrayList<>(claims.getRoles()));
            http.setAttribute(SUBJECT_ATTRIBUTE, claims.getSubject());
            // 供非控制器路径（如大模型网关写用量台账）记录操作人
            ActorContext.set(claims.getSubject());
        } catch (BusinessException e) {
            writeError(resp, 401, "E401", e.getMessage());
            return;
        }
        try {
            chain.doFilter(request, response);
        } finally {
            ActorContext.clear();
        }
    }

    /**
     * 免鉴权路径：直接问 {@link EndpointAccessPolicy}，不再自留一份清单。
     *
     * <p>修复前这里手写 5 条（/health、/ready、/actuator/health、login、refresh），
     * 与策略表的 PUBLIC 规则是两份独立清单：只改一处就会出现"过滤器放行但策略拒绝"
     * 或反之。现在单一来源，新增公开端点只需登记一次。</p>
     */
    private boolean isPublic(HttpServletRequest req) {
        String path = req.getRequestURI();
        String contextPath = req.getContextPath();
        if (contextPath != null && !contextPath.isEmpty() && path.startsWith(contextPath)) {
            path = path.substring(contextPath.length());
        }
        return EndpointAccessPolicy.decide(req.getMethod(), path).getKind()
                == EndpointAccessPolicy.Kind.PUBLIC;
    }

    private void writeError(HttpServletResponse resp, int status, String code, String message)
            throws IOException {
        resp.setStatus(status);
        resp.setContentType(MediaType.APPLICATION_JSON_VALUE);
        resp.setCharacterEncoding(StandardCharsets.UTF_8.name());
        ApiResponse<?> body = ApiResponse.fail(code, message, TraceContext.get());
        resp.getWriter().write(objectMapper.writeValueAsString(body));
    }
}
