package com.njivt.talent.auth;

/**
 * M6 / T-055 / spec 4.1：六类角色。
 * 三员（SYSTEM_ADMIN/SECURITY_ADMIN/AUDITOR）职责分立，见 INV-08。
 */
public enum Role {
    SYSTEM_ADMIN("系统管理员"),
    SECURITY_ADMIN("安全管理员"),
    AUDITOR("审计员"),
    PROFESSIONAL_LEAD("专业负责人"),
    TEACHER("教师"),
    DATA_ANALYST("数据分析员");

    private final String label;
    Role(String label) { this.label = label; }
    public String getLabel() { return label; }

    public static Role parse(String name) {
        if (name == null) throw new IllegalArgumentException("角色不能为空");
        for (Role r : values()) if (r.name().equalsIgnoreCase(name.trim())) return r;
        throw new IllegalArgumentException("未知角色: " + name);
    }
}
