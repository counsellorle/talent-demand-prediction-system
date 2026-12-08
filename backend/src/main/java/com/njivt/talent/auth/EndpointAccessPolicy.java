package com.njivt.talent.auth;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * P0 / AC-31：端点 → 权限的唯一登记表（默认拒绝）。
 *
 * <p>修复前只有 4 个控制器做了 RBAC，12 个业务控制器只靠 JWT 认证——
 * 任何已登录角色都能建课程、导入数据、生成报告。这里把"哪个端点要哪个权限"
 * 集中成一张表，由 {@link EndpointPermissionFilter} 统一执行，避免逐控制器漏配。</p>
 *
 * <p>四类决策：
 * <ul>
 *   <li>PUBLIC：登录/刷新/探针，无需令牌；</li>
 *   <li>CONTROLLER：三员域（账号/角色/审计/大模型），控制器内已有 RBAC 校验且需要更细的职责边界提示；</li>
 *   <li>PERMISSION：本表指定权限，由过滤器断言；</li>
 *   <li>DENY：未登记端点一律拒绝——新增端点必须显式登记，不会默默裸奔。</li>
 * </ul>
 */
public final class EndpointAccessPolicy {

    public enum Kind { PUBLIC, CONTROLLER, PERMISSION, DENY }

    /** 决策结果（不可变）。 */
    public static final class Decision {
        private final Kind kind;
        private final Permission permission;

        private Decision(Kind kind, Permission permission) {
            this.kind = kind;
            this.permission = permission;
        }

        public Kind getKind() { return kind; }
        public Permission getPermission() { return permission; }
    }

    private static final class Rule {
        private final String method;
        private final Pattern path;
        private final Kind kind;
        private final Permission permission;

        Rule(String method, String pathRegex, Kind kind, Permission permission) {
            this.method = method;
            this.path = Pattern.compile(pathRegex);
            this.kind = kind;
            this.permission = permission;
        }

        boolean matches(String m, String p) {
            return method.equals(m) && path.matcher(p).matches();
        }
    }

    private static final List<Rule> RULES = new ArrayList<Rule>();

    private static void publicEndpoint(String method, String pathRegex) {
        RULES.add(new Rule(method, pathRegex, Kind.PUBLIC, null));
    }

    private static void controllerEnforced(String method, String pathRegex) {
        RULES.add(new Rule(method, pathRegex, Kind.CONTROLLER, null));
    }

    private static void requires(String method, String pathRegex, Permission permission) {
        RULES.add(new Rule(method, pathRegex, Kind.PERMISSION, permission));
    }

    static {
        // ---------------- 公开：获取令牌与探针 ----------------
        publicEndpoint("POST", "^/api/v1/auth/login$");
        publicEndpoint("POST", "^/api/v1/auth/refresh$");
        publicEndpoint("GET", "^/health$");
        publicEndpoint("GET", "^/ready$");
        publicEndpoint("GET", "^/actuator/health$");

        // ---------------- 三员域：控制器内已按 USER_MANAGE / AUDIT_* / AI_* 校验 ----------------
        controllerEnforced("GET", "^/api/v1/accounts$");
        controllerEnforced("POST", "^/api/v1/accounts$");
        controllerEnforced("PUT", "^/api/v1/accounts/\\d+$");
        controllerEnforced("DELETE", "^/api/v1/accounts/\\d+$");
        controllerEnforced("GET", "^/api/v1/users$");
        controllerEnforced("GET", "^/api/v1/roles$");
        controllerEnforced("GET", "^/api/v1/audit/logs$");
        controllerEnforced("POST", "^/api/v1/audit/export$");
        for (String m : new String[]{"GET", "POST", "PUT", "DELETE"}) {
            controllerEnforced(m, "^/api/v1/ai(/.*)?$");
        }

        // ---------------- 分析/预测：查看类 ----------------
        requires("GET", "^/api/v1/overview/(summary|demand|filters)$", Permission.ANALYSIS_VIEW);
        requires("GET", "^/api/v1/analytics/prediction$", Permission.PREDICTION_VIEW);
        requires("GET", "^/api/v1/predictions$", Permission.PREDICTION_VIEW);
        requires("GET", "^/api/v1/predictions/warnings$", Permission.PREDICTION_VIEW);
        requires("POST", "^/api/v1/predictions/(run|evaluate)$", Permission.PREDICTION_VIEW);
        requires("GET", "^/api/v1/tasks/\\d+$", Permission.ANALYSIS_VIEW);

        // ---------------- 课程体系 ----------------
        requires("GET", "^/api/v1/courses$", Permission.ANALYSIS_VIEW);
        requires("GET", "^/api/v1/knowledge-points$", Permission.ANALYSIS_VIEW);
        requires("GET", "^/api/v1/project-cases$", Permission.ANALYSIS_VIEW);
        requires("GET", "^/api/v1/curriculum/delivery-check$", Permission.ANALYSIS_VIEW);
        requires("GET", "^/api/v1/course-updates$", Permission.ANALYSIS_VIEW);
        requires("POST", "^/api/v1/courses$", Permission.COURSE_UPDATE_APPROVE);
        requires("POST", "^/api/v1/knowledge-points$", Permission.COURSE_UPDATE_APPROVE);
        requires("POST", "^/api/v1/curriculum/knowledge-points/map$", Permission.COURSE_UPDATE_APPROVE);
        requires("POST", "^/api/v1/course-updates$", Permission.COURSE_UPDATE_SUBMIT);
        requires("POST", "^/api/v1/course-updates/\\d+/approve$", Permission.COURSE_UPDATE_APPROVE);

        // ---------------- 调整建议 ----------------
        requires("GET", "^/api/v1/adjustments$", Permission.ANALYSIS_VIEW);
        requires("GET", "^/api/v1/adjustments/annual-check$", Permission.ANALYSIS_VIEW);
        requires("POST", "^/api/v1/adjustments$", Permission.BUSINESS_DATA_APPROVE);
        requires("POST", "^/api/v1/adjustments/derive$", Permission.BUSINESS_DATA_APPROVE);
        requires("POST", "^/api/v1/adjustments/\\d+/confirm$", Permission.ADJUSTMENT_CONFIRM);

        // ---------------- 报告 ----------------
        requires("GET", "^/api/v1/reports$", Permission.ANALYSIS_VIEW);
        requires("GET", "^/api/v1/reports/\\d+/download$", Permission.RESOURCE_DOWNLOAD);
        requires("GET", "^/api/v1/reports/annual/\\d+$", Permission.ANALYSIS_VIEW);
        requires("POST", "^/api/v1/reports$", Permission.REPORT_COMPILE);
        requires("POST", "^/api/v1/reports/annual/generate$", Permission.REPORT_COMPILE);

        // ---------------- 技能标签 ----------------
        requires("GET", "^/api/v1/tags$", Permission.ANALYSIS_VIEW);
        requires("PATCH", "^/api/v1/tags/\\d+$", Permission.TAG_CORRECT);

        // ---------------- 采集与导入 ----------------
        requires("POST", "^/api/v1/collection/tasks$", Permission.COLLECTION_CONFIG);
        requires("POST", "^/api/v1/collection/tasks/\\d+/run$", Permission.COLLECTION_CONFIG);
        requires("POST", "^/api/v1/collection/import$", Permission.COLLECTION_CONFIG);
        requires("GET", "^/api/v1/collection/tasks$", Permission.ANALYSIS_VIEW);
        requires("GET", "^/api/v1/collection/tasks/\\d+$", Permission.ANALYSIS_VIEW);
        requires("GET", "^/api/v1/collection/tasks/\\d+/runs$", Permission.ANALYSIS_VIEW);
        requires("GET", "^/api/v1/collection/summary$", Permission.ANALYSIS_VIEW);
        requires("GET", "^/api/v1/collection/import/limits$", Permission.ANALYSIS_VIEW);
    }

    private EndpointAccessPolicy() {
    }

    /** 端点决策：先匹配先返回；未匹配即 DENY（默认拒绝）。 */
    public static Decision decide(String method, String path) {
        if (method == null || path == null) {
            return new Decision(Kind.DENY, null);
        }
        for (Rule rule : RULES) {
            if (rule.matches(method, path)) {
                return new Decision(rule.kind, rule.permission);
            }
        }
        return new Decision(Kind.DENY, null);
    }
}
