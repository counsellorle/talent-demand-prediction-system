package com.njivt.talent.audit;

import com.njivt.talent.auth.Permission;
import com.njivt.talent.auth.RbacPolicy;
import com.njivt.talent.auth.RequestRoles;
import com.njivt.talent.common.log.TraceContext;
import com.njivt.talent.common.response.ApiResponse;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;

/**
 * M6 / T-058 / AC-25 / REQ-18：审计日志与报表导出 API。
 * - GET  /api/v1/audit/logs   审计员只读查全量日志；
 * - POST /api/v1/audit/export 审计员导出审计报表（CSV）。
 * 角色权威来源：JWT 过滤器注入的 request attribute（ADR-04），不接受请求参数指定（AC-31）。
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

    /** 审计日志查询（只读）。角色只认 JWT 注入属性（AC-31）。 */
    @GetMapping("/logs")
    public ApiResponse<?> logs(HttpServletRequest request) {
        rbac.assertPermission(RequestRoles.roleOf(request), Permission.AUDIT_LOG_VIEW);
        return ApiResponse.ok(service.queryAll(), TraceContext.get());
    }

    /** 审计报表导出（CSV，只读）。 */
    @PostMapping("/export")
    public ResponseEntity<String> export(HttpServletRequest request) {
        rbac.assertPermission(RequestRoles.roleOf(request), Permission.AUDIT_EXPORT);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .body(service.exportCsv());
    }
}
