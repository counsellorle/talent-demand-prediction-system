package com.njivt.talent.auth;

import com.njivt.talent.audit.AuditService;
import com.njivt.talent.common.exception.BusinessException;
import com.njivt.talent.common.exception.ErrorCode;
import com.njivt.talent.common.log.TraceContext;
import com.njivt.talent.common.response.ApiResponse;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Collection;
import java.util.List;

/**
 * 账号维护 API（M9 / AC-25）。
 *
 * <p>原系统只能在 .env 的 AUTH_ACCOUNTS 里改账号，改完必须重建容器，
 * 页面上又没有入口——系统管理员实际上无法增删账号。这里补齐：
 * 列表、新增、改角色/启停/重置口令、删除，全部走 USER_MANAGE 权限校验。</p>
 *
 * <p>失败一律显式：越权 E403、参数不合规 E400、不存在 E404，不做静默忽略。
 * 所有写操作写审计日志，满足"敏感操作留痕可追溯"。</p>
 */
@RestController
@RequestMapping("/api/v1/accounts")
public class AccountController {

    private final AccountAdmin admin;
    private final RbacPolicy rbac;
    private final AuditService audit;

    public AccountController(AccountAdmin admin, RbacPolicy rbac, AuditService audit) {
        this.admin = admin;
        this.rbac = rbac;
        this.audit = audit;
    }

    @GetMapping
    public ApiResponse<List<AccountAdmin.AccountRecord>> list(
            @RequestParam(name = "role", required = false) String roleName,
            javax.servlet.http.HttpServletRequest request) {
        requireManage(roleName, request);
        return ApiResponse.ok(admin.list(), TraceContext.get());
    }

    @PostMapping
    public ApiResponse<AccountAdmin.AccountRecord> create(@RequestBody AccountRequest req,
                                                         @RequestParam(name = "role", required = false) String roleName,
                                                         javax.servlet.http.HttpServletRequest request) {
        requireManage(roleName, request);
        if (req == null) throw new BusinessException(ErrorCode.VALIDATION_ERROR, "请求体不能为空");
        AccountAdmin.AccountRecord created = admin.create(req.getUsername(), req.getPassword(),
                req.getRole(), req.getRemark());
        audit.record(actor(request), "ACCOUNT_CREATE",
                "新增账号 " + created.getUsername() + " 角色=" + created.getRole(), "success");
        return ApiResponse.ok(created, TraceContext.get());
    }

    @PutMapping("/{id}")
    public ApiResponse<AccountAdmin.AccountRecord> update(@PathVariable Long id,
                                                         @RequestBody AccountRequest req,
                                                         @RequestParam(name = "role", required = false) String roleName,
                                                         javax.servlet.http.HttpServletRequest request) {
        requireManage(roleName, request);
        if (req == null) throw new BusinessException(ErrorCode.VALIDATION_ERROR, "请求体不能为空");
        AccountAdmin.AccountRecord updated = admin.update(id, req.getRole(), req.getStatus(),
                req.getPassword(), req.getRemark(), actor(request));
        audit.record(actor(request), "ACCOUNT_UPDATE",
                "修改账号 " + updated.getUsername() + " 角色=" + updated.getRole()
                        + " 状态=" + updated.getStatus()
                        + (req.getPassword() == null || req.getPassword().isEmpty() ? "" : " 已重置口令"),
                "success");
        return ApiResponse.ok(updated, TraceContext.get());
    }

    @DeleteMapping("/{id}")
    public ApiResponse<String> delete(@PathVariable Long id,
                                      @RequestParam(name = "role", required = false) String roleName,
                                      javax.servlet.http.HttpServletRequest request) {
        requireManage(roleName, request);
        admin.delete(id, actor(request));
        audit.record(actor(request), "ACCOUNT_DELETE", "删除账号 id=" + id, "success");
        return ApiResponse.ok("已删除", TraceContext.get());
    }

    // ------------------------------------------------------------------ 内部

    private void requireManage(String roleName, javax.servlet.http.HttpServletRequest request) {
        Role role = resolveRole(roleName, request);
        rbac.assertPermission(role, Permission.USER_MANAGE);
    }

    private String actor(javax.servlet.http.HttpServletRequest request) {
        Object subject = request.getAttribute(JwtAuthFilter.SUBJECT_ATTRIBUTE);
        return subject instanceof String ? (String) subject : null;
    }

    private Role resolveRole(String roleName, javax.servlet.http.HttpServletRequest request) {
        Object roles = request.getAttribute(JwtAuthFilter.ROLES_ATTRIBUTE);
        if (roles instanceof Collection && !((Collection<?>) roles).isEmpty()) {
            Object first = ((Collection<?>) roles).iterator().next();
            try {
                return Role.parse(String.valueOf(first));
            } catch (IllegalArgumentException e) {
                return null;
            }
        }
        try {
            return Role.parse(roleName);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** 请求体：新增用 username/password/role，修改用 role/status/password/remark。 */
    public static class AccountRequest {
        private String username;
        private String password;
        private String role;
        private String status;
        private String remark;

        public String getUsername() { return username; }
        public void setUsername(String v) { this.username = v; }
        public String getPassword() { return password; }
        public void setPassword(String v) { this.password = v; }
        public String getRole() { return role; }
        public void setRole(String v) { this.role = v; }
        public String getStatus() { return status; }
        public void setStatus(String v) { this.status = v; }
        public String getRemark() { return remark; }
        public void setRemark(String v) { this.remark = v; }
    }
}
