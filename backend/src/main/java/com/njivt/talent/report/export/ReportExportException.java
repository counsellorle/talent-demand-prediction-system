package com.njivt.talent.report.export;

/** 导出失败显式异常：携带可读原因，禁止静默输出损坏文件。 */
public class ReportExportException extends RuntimeException {
    public ReportExportException(String message) { super(message); }
    public ReportExportException(String message, Throwable cause) { super(message, cause); }
}
