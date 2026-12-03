package com.njivt.talent.report.export;

import com.njivt.talent.report.domain.ReportContent;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.apache.poi.xwpf.usermodel.XWPFTableCell;
import org.apache.poi.xwpf.usermodel.XWPFTableRow;

import java.io.ByteArrayOutputStream;
import java.util.List;

/**
 * T-046 / AC-22：Word 导出（POI XWPFDocument，D-07）。
 * 模板化正文与表格；中文由 POI 原生支持，无乱码风险。
 */
public class WordExporter implements ReportExporter {

    @Override public String format() { return "WORD"; }
    @Override public String extension() { return "docx"; }

    @Override
    public byte[] export(ReportContent content) {
        if (content == null) throw new ReportExportException("报告内容为空，无法导出 Word");
        try (XWPFDocument doc = new XWPFDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            // 标题
            XWPFParagraph title = doc.createParagraph();
            org.apache.poi.xwpf.usermodel.XWPFRun titleRun = title.createRun();
            titleRun.setText(content.getTitle() == null ? "" : content.getTitle());
            titleRun.setBold(true);
            if (content.getPeriod() != null) {
                doc.createParagraph().createRun().setText("报告周期：" + content.getPeriod());
            }
            // 章节正文
            if (content.getSections() != null) {
                for (ReportContent.Section section : content.getSections()) {
                    if (section == null) continue;
                    if (section.getHeading() != null) {
                        XWPFParagraph heading = doc.createParagraph();
                        org.apache.poi.xwpf.usermodel.XWPFRun run = heading.createRun();
                        run.setText(section.getHeading());
                        run.setBold(true);
                    }
                    if (section.getParagraphs() != null) {
                        for (String p : section.getParagraphs()) {
                            doc.createParagraph().createRun().setText(p == null ? "" : p);
                        }
                    }
                }
            }
            // 表格
            if (content.getTableHeaders() != null && !content.getTableHeaders().isEmpty()) {
                XWPFTable table = doc.createTable();
                writeRow(table.getRow(0), content.getTableHeaders());
                if (content.getTableRows() != null) {
                    for (List<String> row : content.getTableRows()) {
                        writeRow(table.createRow(), row);
                    }
                }
            }
            // 来源链路（INV-11）
            if (content.getSourceRefs() != null && !content.getSourceRefs().isEmpty()) {
                doc.createParagraph().createRun().setText("数据来源：" + String.join("、", content.getSourceRefs()));
            }
            doc.write(out);
            return out.toByteArray();
        } catch (Exception e) {
            throw new ReportExportException("Word 导出失败: " + e.getMessage(), e);
        }
    }

    private static void writeRow(XWPFTableRow row, List<String> values) {
        for (int i = 0; i < values.size(); i++) {
            XWPFTableCell cell = i < row.getTableCells().size() ? row.getCell(i) : row.addNewTableCell();
            cell.setText(values.get(i) == null ? "" : values.get(i));
        }
    }
}
