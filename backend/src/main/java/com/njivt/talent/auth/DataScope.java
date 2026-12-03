package com.njivt.talent.auth;

/**
 * M6 / T-055 / spec 4.2：数据范围维度（角色-功能-数据三维权限的第三维）。
 */
public enum DataScope {
    SYSTEM_CONFIG("系统配置数据"),
    PERMISSION_POLICY("权限与策略配置数据"),
    AUDIT_LOG("全量日志（只读）"),
    BUSINESS_DATA("业务数据（所在高校及长三角区域）"),
    OWN_UNIT("所在高校数据及公开统计数据"),
    AUTHORIZED_RAW("授权范围内的原始与治理数据");

    private final String label;
    DataScope(String label) { this.label = label; }
    public String getLabel() { return label; }
}
