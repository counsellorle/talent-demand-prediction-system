package com.njivt.talent.auth;

/**
 * M6 / T-055 / spec 4.2：功能权限枚举。isWrite 标识写操作，用于强制审计员只读（INV-07）。
 */
public enum Permission {
    // 管理与安全类（三员域）
    USER_MANAGE("用户与角色维护", true),
    PERMISSION_APPROVE("权限分配审批", true),
    SECURITY_POLICY_CONFIG("安全/口令策略配置", true),
    AUDIT_POLICY_CONFIG("审计策略管理", true),
    SYSTEM_CONFIG("系统参数配置", true),
    TASK_SCHEDULE("任务调度", true),
    BACKUP_RESTORE("备份恢复", true),
    AUDIT_LOG_VIEW("审计日志查看", false),
    AUDIT_EXPORT("审计报表导出", false),
    /** M9：大模型网关配置（地址/密钥/模型/参数）——属于系统参数，仅系统管理员持有。 */
    AI_CONFIG("大模型配置", true),
    /** M9：大模型 token 用量查看（只读）。 */
    AI_USAGE_VIEW("大模型用量查看", false),

    // 业务类
    BUSINESS_DATA_APPROVE("业务数据审批", true),
    COURSE_UPDATE_SUBMIT("课程更新建议提交", true),
    COURSE_UPDATE_APPROVE("课程更新审批", true),
    ADJUSTMENT_CONFIRM("调整建议确认", true),
    COLLECTION_CONFIG("采集任务配置", true),
    QUALITY_MANAGE("数据质量管理", true),
    TAG_CORRECT("标签校正", true),
    REPORT_COMPILE("报告编制", true),
    /**
     * REQ-16 关键流程「汇总依据 → 编制 → 导出 → 归档」的第 3 步。
     * 与 RESOURCE_DOWNLOAD 分开：后者是课程/项目资源下载（spec 4.2 教师条），
     * 报告导出是编制流程的收尾动作，编制者必须能导出自己的成果。
     */
    REPORT_EXPORT("报告导出", false),
    ANALYSIS_VIEW("分析结果查看", false),
    PREDICTION_VIEW("预测结果查看", false),
    RESOURCE_DOWNLOAD("资源下载", false);

    private final String label;
    private final boolean write;
    Permission(String label, boolean write) { this.label = label; this.write = write; }
    public String getLabel() { return label; }
    public boolean isWrite() { return write; }
}
