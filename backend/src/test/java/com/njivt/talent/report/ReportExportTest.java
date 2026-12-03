package com.njivt.talent.report;

import com.njivt.talent.report.domain.ReportContent;
import com.njivt.talent.report.domain.ReportFormat;
import com.njivt.talent.report.export.ExcelExporter;
import com.njivt.talent.report.export.PdfExporter;
import com.njivt.talent.report.export.ReportExportException;
import com.njivt.talent.report.export.WordExporter;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * M5 / AC-22：三格式导出测试（先证后码）。
 * - Word/Excel：POI 生成、内容可回读；
 * - PDF：内嵌中文字体，PDFTextStripper 回读中文正常；字体缺失显式失败；
 * - INV-12：报告 formats 必须含 WORD/PDF/EXCEL 三种，缺一拒绝。
 */
class ReportExportTest {

    private static ReportContent sampleContent() {
        ReportContent c = new ReportContent();
        c.setTitle("高校产业人才需求年度报告");
        c.setPeriod("2026");
        c.setSourceRefs(Arrays.asList("公开招聘平台", "企业官网"));
        ReportContent.Section s = new ReportContent.Section();
        s.setHeading("一、需求概览");
        s.setParagraphs(Collections.singletonList("本年度人工智能方向人才需求持续增长。"));
        c.setSections(Collections.singletonList(s));
        c.setTableHeaders(Arrays.asList("技能", "需求数", "来源"));
        c.setTableRows(Collections.singletonList(Arrays.asList("Java", "230", "公开招聘平台")));
        return c;
    }

    private static String chineseFontPath() {
        String[] candidates = {
                "C:/Windows/Fonts/simhei.ttf",
                "C:/Windows/Fonts/msyh.ttc",
                "C:/Windows/Fonts/simsun.ttc",
                System.getProperty("app.report.font-path")
        };
        for (String p : candidates) {
            if (p != null && new File(p).isFile()) return p;
        }
        return null;
    }

    @Test
    void word_导出后可回读中文内容() throws Exception {
        byte[] bytes = new WordExporter().export(sampleContent());
        assertTrue(bytes.length > 0, "Word 导出不应为空");
        try (XWPFDocument doc = new XWPFDocument(new ByteArrayInputStream(bytes))) {
            StringBuilder sb = new StringBuilder();
            for (org.apache.poi.xwpf.usermodel.XWPFParagraph p : doc.getParagraphs()) {
                sb.append(p.getText()).append('\n');
            }
            String text = sb.toString();
            assertTrue(text.contains("高校产业人才需求年度报告"), "Word 应含中文标题，实际=" + text);
            assertTrue(text.contains("需求概览"), "Word 应含章节标题");
        }
    }

    @Test
    void excel_导出后可回读表头与数据() throws Exception {
        byte[] bytes = new ExcelExporter().export(sampleContent());
        assertTrue(bytes.length > 0, "Excel 导出不应为空");
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            Sheet sheet = wb.getSheetAt(0);
            Row header = sheet.getRow(0);
            assertEquals("技能", header.getCell(0).getStringCellValue());
            Row row = sheet.getRow(1);
            assertEquals("Java", row.getCell(0).getStringCellValue());
        }
    }

    @Test
    void excel_大批量明细流式导出不溢出且行数正确() throws Exception {
        ReportContent c = sampleContent();
        List<List<String>> rows = new ArrayList<>();
        for (int i = 0; i < 1500; i++) {
            rows.add(Arrays.asList("技能" + i, String.valueOf(100 + i), "公开招聘平台"));
        }
        c.setTableRows(rows);
        byte[] bytes = new ExcelExporter().export(c);
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            Sheet sheet = wb.getSheetAt(0);
            assertEquals(1501, sheet.getLastRowNum() + 1, "表头+1500 行明细应完整");
        }
    }

    @Test
    void pdf_内嵌中文字体回读正常() throws Exception {
        String font = chineseFontPath();
        Assumptions.assumeTrue(font != null, "环境无中文字体，跳过 PDF 中文回读断言");
        byte[] bytes = new PdfExporter(font).export(sampleContent());
        assertTrue(bytes.length > 0, "PDF 导出不应为空");
        try (PDDocument doc = PDDocument.load(new ByteArrayInputStream(bytes))) {
            assertTrue(doc.getNumberOfPages() >= 1, "PDF 至少 1 页");
            String text = new PDFTextStripper().getText(doc);
            assertTrue(text.contains("高校产业人才需求年度报告"), "PDF 应可回读中文标题，实际=" + text);
            assertTrue(text.contains("人工智能"), "PDF 应可回读中文正文");
        }
    }

    @Test
    void pdf_字体缺失时显式失败不输出损坏文件() {
        ReportExportException ex = assertThrows(ReportExportException.class,
                () -> new PdfExporter("C:/definitely/not/exists/font.ttf").export(sampleContent()));
        assertTrue(ex.getMessage().contains("字体"), "失败信息应指明字体问题");
    }

    @Test
    void inv12_报告格式必须含三种导出格式() {
        assertTrue(ReportFormat.allRequired().containsAll(
                Arrays.asList(ReportFormat.WORD, ReportFormat.PDF, ReportFormat.EXCEL)),
                "INV-12 要求 WORD/PDF/EXCEL 三种格式齐全");
        assertEquals(3, ReportFormat.allRequired().size());
    }

    @Test
    void 导出器声明各自格式与扩展名() {
        assertEquals("WORD", new WordExporter().format());
        assertEquals("docx", new WordExporter().extension());
        assertEquals("EXCEL", new ExcelExporter().format());
        assertEquals("xlsx", new ExcelExporter().extension());
        assertEquals("PDF", new PdfExporter("x").format());
        assertEquals("pdf", new PdfExporter("x").extension());
    }
}
