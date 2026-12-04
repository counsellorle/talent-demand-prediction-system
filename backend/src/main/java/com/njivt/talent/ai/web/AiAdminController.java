package com.njivt.talent.ai.web;

import com.njivt.talent.ai.gateway.LlmGateway;
import com.njivt.talent.ai.settings.AiProvider;
import com.njivt.talent.ai.settings.AiSettingsService;
import com.njivt.talent.audit.AuditService;
import com.njivt.talent.auth.JwtAuthFilter;
import com.njivt.talent.auth.Permission;
import com.njivt.talent.auth.RbacPolicy;
import com.njivt.talent.auth.Role;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * AI 配置与用量 API（M9）。
 *
 * <ul>
 *   <li>GET  /ai/overview           一屏看全：当前生效配置 + 供应商列表 + token 用量</li>
 *   <li>GET  /ai/providers          供应商列表（密钥脱敏）</li>
 *   <li>POST /ai/providers          新增配置</li>
 *   <li>PUT  /ai/providers/{id}     修改配置（密钥留空表示不修改）</li>
 *   <li>POST /ai/providers/{id}/default  设为当前生效配置</li>
 *   <li>POST /ai/providers/{id}/test     连通性测试（真实发一次最小请求，记录 token）</li>
 *   <li>DELETE /ai/providers/{id}   删除配置（至少保留一条）</li>
 *   <li>GET  /ai/usage?days=30      用量汇总：区间总量、按模型/场景、日趋势、最近调用</li>
 * </ul>
 *
 * <p>权限：配置读写需要 AI_CONFIG（系统管理员）；用量只读允许 AI_USAGE_VIEW（系统管理员、数据分析员）。
 * 越权显式 E403，不静默返回空数据。</p>
 */
@RestController
@RequestMapping("/api/v1/ai")
public class AiAdminController {

    private final AiSettingsService settings;
    private final LlmGateway gateway;
    private final RbacPolicy rbac;
    private final AuditService audit;

    public AiAdminController(AiSettingsService settings, LlmGateway gateway,
                             RbacPolicy rbac, AuditService audit) {
        this.settings = settings;
        this.gateway = gateway;
        this.rbac = rbac;
        this.audit = audit;
    }

    @GetMapping("/overview")
    public ApiResponse<Map<String, Object>> overview(
            @RequestParam(name = "days", defaultValue = "30") int days,
            @RequestParam(name = "role", required = false) String roleName,
            javax.servlet.http.HttpServletRequest request) {
        Role role = resolveRole(roleName, request);
        boolean canConfig = rbac.hasPermission(role, Permission.AI_CONFIG);
        boolean canView = canConfig || rbac.hasPermission(role, Permission.AI_USAGE_VIEW);
        if (!canView) {
            rbac.assertPermission(role, Permission.AI_USAGE_VIEW);
        }
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("effective", settings.effectiveInfo());
        out.put("providers", canConfig ? settings.listMasked() : null);
        out.put("usage", settings.usage(days));
        out.put("canConfig", canConfig);
        return ApiResponse.ok(out, TraceContext.get());
    }

    @GetMapping("/providers")
    public ApiResponse<List<AiProvider>> providers(@RequestParam(name = "role", required = false) String roleName,
                                                   javax.servlet.http.HttpServletRequest request) {
        requireConfig(roleName, request);
        return ApiResponse.ok(settings.listMasked(), TraceContext.get());
    }

    @PostMapping("/providers")
    public ApiResponse<AiProvider> create(@RequestBody AiProvider req,
                                          @RequestParam(name = "role", required = false) String roleName,
                                          javax.servlet.http.HttpServletRequest request) {
        requireConfig(roleName, request);
        if (req == null) throw new BusinessException(ErrorCode.VALIDATION_ERROR, "请求体不能为空");
        AiProvider created = settings.create(req);
        audit.record(actor(request), "AI_PROVIDER_CREATE",
                "新增大模型配置 " + created.getName() + " 模型=" + created.getChatModel(), "success");
        return ApiResponse.ok(created, TraceContext.get());
    }

    @PutMapping("/providers/{id}")
    public ApiResponse<AiProvider> update(@PathVariable Long id, @RequestBody AiProvider req,
                                          @RequestParam(name = "role", required = false) String roleName,
                                          javax.servlet.http.HttpServletRequest request) {
        requireConfig(roleName, request);
        if (req == null) throw new BusinessException(ErrorCode.VALIDATION_ERROR, "请求体不能为空");
        AiProvider updated = settings.update(id, req);
        audit.record(actor(request), "AI_PROVIDER_UPDATE",
                "修改大模型配置 " + updated.getName() + " 模型=" + updated.getChatModel(), "success");
        return ApiResponse.ok(updated, TraceContext.get());
    }

    @PostMapping("/providers/{id}/default")
    public ApiResponse<AiProvider> setDefault(@PathVariable Long id,
                                              @RequestParam(name = "role", required = false) String roleName,
                                              javax.servlet.http.HttpServletRequest request) {
        requireConfig(roleName, request);
        AiProvider p = settings.setDefault(id);
        audit.record(actor(request), "AI_PROVIDER_DEFAULT", "切换生效大模型配置为 " + p.getName(), "success");
        return ApiResponse.ok(p, TraceContext.get());
    }

    @DeleteMapping("/providers/{id}")
    public ApiResponse<String> delete(@PathVariable Long id,
                                      @RequestParam(name = "role", required = false) String roleName,
                                      javax.servlet.http.HttpServletRequest request) {
        requireConfig(roleName, request);
        if (settings.listRaw().size() <= 1) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR,
                    "至少保留一条大模型配置，避免系统失去可用网关");
        }
        settings.delete(id);
        audit.record(actor(request), "AI_PROVIDER_DELETE", "删除大模型配置 id=" + id, "success");
        return ApiResponse.ok("已删除", TraceContext.get());
    }

    /** 连通性测试：用该配置真实发一次最小请求；失败也返回明细（不伪装成功）。 */
    @PostMapping("/providers/{id}/test")
    public ApiResponse<Map<String, Object>> test(@PathVariable Long id,
                                                 @RequestParam(name = "role", required = false) String roleName,
                                                 javax.servlet.http.HttpServletRequest request) {
        requireConfig(roleName, request);
        AiProvider p = settings.requireRaw(id);
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("provider", p.getName());
        out.put("model", p.getChatModel());
        long start = System.currentTimeMillis();
        try {
            String reply = gateway.generate("请回复 ok 两个字符，用于连通性测试。",
                    settings.runtimeConfigFor(id), "TEST");
            out.put("success", true);
            out.put("latencyMs", System.currentTimeMillis() - start);
            out.put("reply", reply == null ? "" : reply.trim());
            out.put("message", "连通正常");
        } catch (RuntimeException e) {
            out.put("success", false);
            out.put("latencyMs", System.currentTimeMillis() - start);
            out.put("message", e.getMessage());
        }
        audit.record(actor(request), "AI_PROVIDER_TEST",
                "测试大模型配置 " + p.getName() + " 结果=" + out.get("success"), "success");
        return ApiResponse.ok(out, TraceContext.get());
    }

    @GetMapping("/usage")
    public ApiResponse<Map<String, Object>> usage(@RequestParam(name = "days", defaultValue = "30") int days,
                                                  @RequestParam(name = "role", required = false) String roleName,
                                                  javax.servlet.http.HttpServletRequest request) {
        Role role = resolveRole(roleName, request);
        if (!rbac.hasPermission(role, Permission.AI_USAGE_VIEW)
                && !rbac.hasPermission(role, Permission.AI_CONFIG)) {
            rbac.assertPermission(role, Permission.AI_USAGE_VIEW);
        }
        return ApiResponse.ok(settings.usage(days), TraceContext.get());
    }

    // ------------------------------------------------------------------ 内部

    private void requireConfig(String roleName, javax.servlet.http.HttpServletRequest request) {
        rbac.assertPermission(resolveRole(roleName, request), Permission.AI_CONFIG);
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
}
