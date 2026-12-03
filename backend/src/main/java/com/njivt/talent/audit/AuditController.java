package com.njivt.talent.audit;

import com.njivt.talent.auth.JwtAuthFilter;
import com.njivt.talent.auth.Permission;
import com.njivt.talent.auth.RbacPolicy;
import com.njivt.talent.auth.Role;
import com.njivt.talent.common.log.TraceContext;
import com.njivt.talent.common.response.ApiResponse;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;
import java.util.Collection;

/**
 * M6 / T-058 / AC-25 / REQ-18：审计日志与报表导出 API。
 * - GET  /api/v1/audit/logs   审计员只读查全量日志；
 * - POST /api/v1/audit/export 审计员导出审计报表（CSV）。
 * 角色权威来源：JWT 过滤器注入的 request attribute（ADR-04）；无过滤器时回退请求参数（联调兼容）。
 */
@RestController
@RequestMapping("/api/v1/audit")
public class AuditController {

    private final AuditService service;
    private final RbacPolicy rbac;

    public AuditController(AuditService service, RbacPolicy rbac) {
        this.service = service;
        this.rbac = rbac;
    }

    /** 审计日志查询（只读）。 */
    @GetMapping("/logs")
    public ApiResponse<?> logs(@RequestParam(name = "role", required = false) String roleName,
                               HttpServletRequest request) {
        Role role = resolveRole(roleName, request);
        rbac.assertPermission(role, Permission.AUDIT_LOG_VIEW);
        return ApiResponse.ok(service.queryAll(), TraceContext.get());
    }

    /** 审计报表导出（CSV，只读）。 */
    @PostMapping("/export")
    public ResponseEntity<String> export(@RequestParam(name = "role", required = false) String roleName,
                                         HttpServletRequest request) {
        Role role = resolveRole(roleName, request);
        rbac.assertPermission(role, Permission.AUDIT_EXPORT);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .body(service.exportCsv());
    }

    /** 角色解析：优先 JWT 注入的可信角色，回退请求参数（兼容无过滤器联调）。 */
    private Role resolveRole(String roleName, HttpServletRequest request) {
        Object roles = request.getAttribute(JwtAuthFilter.ROLES_ATTRIBUTE);
        if (roles instanceof Collection && !((Collection<?>) roles).isEmpty()) {
            Object first = ((Collection<?>) roles).iterator().next();
            try { return Role.parse(String.valueOf(first)); }
            catch (IllegalArgumentException e) { return null; }
        }
        return parse(roleName);
    }

    private Role parse(String roleName) {
        try { return Role.parse(roleName); }
        catch (IllegalArgumentException e) { return null; }
    }
}
