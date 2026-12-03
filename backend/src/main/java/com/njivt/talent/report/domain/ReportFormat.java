package com.njivt.talent.report.domain;

import java.util.Arrays;
import java.util.List;

/**
 * 报告导出格式【INV-12】。报告必须支持 WORD/PDF/EXCEL 三种格式。
 */
public enum ReportFormat {
    WORD,
    EXCEL,
    PDF;

    /** INV-12 要求的全部格式。 */
    public static List<ReportFormat> allRequired() {
        return Arrays.asList(WORD, PDF, EXCEL);
    }

    /** 按名称解析，非法值显式拒绝。 */
    public static ReportFormat parse(String name) {
        if (name == null) throw new IllegalArgumentException("报告格式不能为空");
        for (ReportFormat f : values()) {
            if (f.name().equalsIgnoreCase(name)) return f;
        }
        throw new IllegalArgumentException("不支持的报告格式: " + name);
    }
}
