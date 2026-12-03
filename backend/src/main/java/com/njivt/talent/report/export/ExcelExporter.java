package com.njivt.talent.report.export;

import com.njivt.talent.report.domain.ReportContent;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;

import java.io.ByteArrayOutputStream;
import java.util.List;

/**
 * T-047 / AC-22：Excel 导出（POI SXSSFWorkbook 流式，D-07）。
 * - 主 sheet「报告明细」：第 0 行表头 + 逐行明细，流式写入避免内存溢出（窗口 500 行）；
 * - 次 sheet「报告说明」：标题/周期/来源链路（INV-11），不与明细混排，便于数据分析。
 */
public class ExcelExporter implements ReportExporter {

    private static final int ROW_ACCESS_WINDOW = 500;

    @Override public String format() { return "EXCEL"; }
    @Override public String extension() { return "xlsx"; }

    @Override
    public byte[] export(ReportContent content) {
        if (content == null) throw new ReportExportException("报告内容为空，无法导出 Excel");
        SXSSFWorkbook wb = new SXSSFWorkbook(ROW_ACCESS_WINDOW);
        try {
            wb.setCompressTempFiles(true);
            writeDetailSheet(wb, content);
            writeInfoSheet(wb, content);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            wb.write(out);
            return out.toByteArray();
        } catch (Exception e) {
            throw new ReportExportException("Excel 导出失败: " + e.getMessage(), e);
        } finally {
            wb.dispose();
            try { wb.close(); } catch (Exception ignored) { }
        }
    }

    /** 明细 sheet：表头在第 0 行，数据逐行流式写入。 */
    private void writeDetailSheet(SXSSFWorkbook wb, ReportContent content) {
        Sheet sheet = wb.createSheet("报告明细");
        int rowIdx = 0;
        if (content.getTableHeaders() != null && !content.getTableHeaders().isEmpty()) {
            Row header = sheet.createRow(rowIdx++);
            for (int i = 0; i < content.getTableHeaders().size(); i++) {
                header.createCell(i).setCellValue(nullToEmpty(content.getTableHeaders().get(i)));
            }
        }
        if (content.getTableRows() != null) {
            for (List<String> values : content.getTableRows()) {
                Row row = sheet.createRow(rowIdx++);
                for (int i = 0; i < values.size(); i++) {
                    row.createCell(i).setCellValue(nullToEmpty(values.get(i)));
                }
            }
        }
    }

    /** 说明 sheet：标题/周期/来源链路（INV-11）。 */
    private void writeInfoSheet(SXSSFWorkbook wb, ReportContent content) {
        Sheet info = wb.createSheet("报告说明");
        int r = 0;
        info.createRow(r++).createCell(0).setCellValue("报告名称");
        info.createRow(r++).createCell(1).setCellValue(nullToEmpty(content.getTitle()));
        if (content.getPeriod() != null) {
            info.createRow(r++).createCell(0).setCellValue("报告周期：" + content.getPeriod());
        }
        if (content.getSourceRefs() != null && !content.getSourceRefs().isEmpty()) {
            info.createRow(r++).createCell(0)
                    .setCellValue("数据来源：" + String.join("、", content.getSourceRefs()));
        }
    }

    private static String nullToEmpty(String s) { return s == null ? "" : s; }
}
