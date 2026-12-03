package com.njivt.talent.report.export;

import com.njivt.talent.report.domain.ReportContent;

/**
 * 报告导出器（D-07）：按格式将中性 ReportContent 渲染为文件字节。
 * 实现须保证：失败显式抛 ReportExportException，绝不返回损坏或空字节冒充成功。
 */
public interface ReportExporter {
    /** 导出格式名（WORD/EXCEL/PDF）。 */
    String format();

    /** 文件扩展名（docx/xlsx/pdf）。 */
    String extension();

    /** 渲染报告内容为文件字节。 */
    byte[] export(ReportContent content);
}
