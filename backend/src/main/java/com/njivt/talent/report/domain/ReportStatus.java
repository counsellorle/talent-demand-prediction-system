package com.njivt.talent.report.domain;

/** 报告生成状态（失败显式，不输出损坏文件）。 */
public enum ReportStatus {
    GENERATING,
    DONE,
    FAILED
}
