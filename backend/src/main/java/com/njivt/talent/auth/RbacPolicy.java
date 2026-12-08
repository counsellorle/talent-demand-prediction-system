package com.njivt.talent.auth;

import com.njivt.talent.common.exception.BusinessException;
import com.njivt.talent.common.exception.ErrorCode;

import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * M6 / T-055 / T-057 / AC-25/30/31 / INV-06/07/08：RBAC 角色-功能-数据三维权限策略。
 *
 * 严格依据 spec 4.2 权限与数据范围矩阵实现：
 * - 系统管理员：系统配置类操作；不审批业务数据、不做权限分配审批（INV-06）；
 * - 安全管理员：权限分配审批 + 安全/口令策略 + 审计策略；业务数据只读；不维护账号、不审批业务数据（OPEN-02）；
 * - 审计员：仅日志与审计报表只读；任何写权限强制拒绝（INV-07）；
 * - 专业负责人 / 教师 / 数据分析员：按业务矩阵配置。
 *
 * 三维：角色(Role) → 功能(Permission) → 数据范围(DataScope)。
 */
public class RbacPolicy {

    private final Map<Role, Set<Permission>> rolePermissions = new EnumMap<>(Role.class);
    private final Map<Role, DataScope> roleDefaultScope = new EnumMap<>(Role.class);
    private final Map<Permission, DataScope> permissionScope = new EnumMap<>(Permission.class);

    public RbacPolicy() {
        // 系统管理员：用户/角色维护、参数、调度、备份；不审批业务数据、不审批权限
        rolePermissions.put(Role.SYSTEM_ADMIN, EnumSet.of(
                Permission.USER_MANAGE, Permission.SYSTEM_CONFIG,
                Permission.TASK_SCHEDULE, Permission.BACKUP_RESTORE,
                Permission.AI_CONFIG, Permission.AI_USAGE_VIEW));
        roleDefaultScope.put(Role.SYSTEM_ADMIN, DataScope.SYSTEM_CONFIG);

        // 安全管理员：权限分配审批、安全/口令策略、审计策略；业务数据只读
        rolePermissions.put(Role.SECURITY_ADMIN, EnumSet.of(
                Permission.PERMISSION_APPROVE, Permission.SECURITY_POLICY_CONFIG,
                Permission.AUDIT_POLICY_CONFIG, Permission.ANALYSIS_VIEW, Permission.PREDICTION_VIEW));
        roleDefaultScope.put(Role.SECURITY_ADMIN, DataScope.PERMISSION_POLICY);

        // 审计员：仅日志与审计报表只读（写权限由 isWrite 强制拦截）
        rolePermissions.put(Role.AUDITOR, EnumSet.of(Permission.AUDIT_LOG_VIEW, Permission.AUDIT_EXPORT));
        roleDefaultScope.put(Role.AUDITOR, DataScope.AUDIT_LOG);

        // 专业负责人：分析/预测查看、课程审批、调整建议确认、资源下载；报告需审阅确认，故可导出
        rolePermissions.put(Role.PROFESSIONAL_LEAD, EnumSet.of(
                Permission.ANALYSIS_VIEW, Permission.PREDICTION_VIEW,
                Permission.COURSE_UPDATE_APPROVE, Permission.ADJUSTMENT_CONFIRM,
                Permission.BUSINESS_DATA_APPROVE, Permission.RESOURCE_DOWNLOAD,
                Permission.REPORT_EXPORT));
        roleDefaultScope.put(Role.PROFESSIONAL_LEAD, DataScope.BUSINESS_DATA);

        // 教师：技能与趋势查询、资源下载、建议提交；报告可导出（与原有资源下载能力对齐）
        rolePermissions.put(Role.TEACHER, EnumSet.of(
                Permission.ANALYSIS_VIEW, Permission.PREDICTION_VIEW,
                Permission.RESOURCE_DOWNLOAD, Permission.COURSE_UPDATE_SUBMIT,
                Permission.REPORT_EXPORT));
        roleDefaultScope.put(Role.TEACHER, DataScope.OWN_UNIT);

        // 数据分析员：采集配置、质量管理、标签校正、报告编制与导出；可查看大模型用量（只读，不配密钥）
        rolePermissions.put(Role.DATA_ANALYST, EnumSet.of(
                Permission.COLLECTION_CONFIG, Permission.QUALITY_MANAGE,
                Permission.TAG_CORRECT, Permission.REPORT_COMPILE, Permission.REPORT_EXPORT,
                Permission.ANALYSIS_VIEW, Permission.PREDICTION_VIEW,
                Permission.AI_USAGE_VIEW));
        roleDefaultScope.put(Role.DATA_ANALYST, DataScope.AUTHORIZED_RAW);

        // 功能 → 数据范围精确映射
        permissionScope.put(Permission.SYSTEM_CONFIG, DataScope.SYSTEM_CONFIG);
        permissionScope.put(Permission.USER_MANAGE, DataScope.SYSTEM_CONFIG);
        permissionScope.put(Permission.TASK_SCHEDULE, DataScope.SYSTEM_CONFIG);
        permissionScope.put(Permission.BACKUP_RESTORE, DataScope.SYSTEM_CONFIG);
        permissionScope.put(Permission.PERMISSION_APPROVE, DataScope.PERMISSION_POLICY);
        permissionScope.put(Permission.SECURITY_POLICY_CONFIG, DataScope.PERMISSION_POLICY);
        permissionScope.put(Permission.AUDIT_POLICY_CONFIG, DataScope.PERMISSION_POLICY);
        permissionScope.put(Permission.AUDIT_LOG_VIEW, DataScope.AUDIT_LOG);
        permissionScope.put(Permission.AUDIT_EXPORT, DataScope.AUDIT_LOG);
    }

    /** 是否拥有某功能权限；审计员写权限强制拒绝（双保险）。 */
    public boolean hasPermission(Role role, Permission permission) {
        if (role == null || permission == null) return false;
        if (role == Role.AUDITOR && permission.isWrite()) return false; // INV-07 强制
        Set<Permission> perms = rolePermissions.get(role);
        return perms != null && perms.contains(permission);
    }

    /** 审计员是否只读（无任一写权限）。 */
    public boolean isReadOnly(Role role) {
        if (role == null) return false;
        for (Permission p : Permission.values()) {
            if (p.isWrite() && hasPermission(role, p)) return false;
        }
        return true;
    }

    /** 功能权限断言：越权抛 E403 并提示职责边界（AC-31）。 */
    public void assertPermission(Role role, Permission permission) {
        if (!hasPermission(role, permission)) {
            String duty = dutyHint(role);
            throw new BusinessException(ErrorCode.FORBIDDEN,
                    "角色[" + (role == null ? "未知" : role.getLabel()) + "]无权限执行["
                            + (permission == null ? "未知操作" : permission.getLabel())
                            + "]；职责边界：" + duty);
        }
    }

    /** 数据范围：优先精确映射，否则取角色默认数据范围。 */
    public DataScope dataScopeOf(Role role, Permission permission) {
        if (permission != null && permissionScope.containsKey(permission)) {
            return permissionScope.get(permission);
        }
        return role == null ? null : roleDefaultScope.get(role);
    }

    /** 角色拥有的功能权限（只读视图）。 */
    public Set<Permission> permissionsOf(Role role) {
        Set<Permission> perms = rolePermissions.get(role);
        return perms == null ? Collections.<Permission>emptySet() : Collections.unmodifiableSet(perms);
    }

    private String dutyHint(Role role) {
        if (role == null) return "未知角色不允许操作";
        switch (role) {
            case SYSTEM_ADMIN: return "系统管理员仅管运维（用户/参数/调度/备份），不参与业务数据审批与权限分配审批";
            case SECURITY_ADMIN: return "安全管理员仅管权限分配与安全策略，不维护用户账号、不审批业务数据";
            case AUDITOR: return "审计员仅只读日志与审计报表，不得修改任何业务或配置数据";
            case PROFESSIONAL_LEAD: return "专业负责人查看分析并确认调整与课程审批";
            case TEACHER: return "教师仅可查询、下载与提交建议";
            case DATA_ANALYST: return "数据分析员仅可采集配置、质量管理、标签校正与报告编制";
            default: return "职责边界以外";
        }
    }
}
