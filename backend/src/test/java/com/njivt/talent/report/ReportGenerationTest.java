package com.njivt.talent.report;

import com.njivt.talent.report.domain.Report;
import com.njivt.talent.report.domain.ReportContent;
import com.njivt.talent.report.domain.ReportFormat;
import com.njivt.talent.report.domain.ReportStatus;
import com.njivt.talent.report.event.ReportEvent;
import com.njivt.talent.report.event.ReportEventPublisher;
import com.njivt.talent.report.export.ReportExportException;
import com.njivt.talent.report.export.ReportExporter;
import com.njivt.talent.report.repository.InMemoryReportRepository;
import com.njivt.talent.report.repository.ReportRepository;
import com.njivt.talent.report.service.ReportGenerationService;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * M5 / T-045 / AC-22：报告生成编排测试（先证后码）。
 * - 三种格式全部生成、状态 DONE、文件非空；
 * - INV-11 来源链路写入报告；
 * - 导出失败显式：状态 FAILED + failMessage，不残留损坏文件；
 * - 事件发布（RocketMQ 薄适配点）在生成后触发。
 */
class ReportGenerationTest {

    private static ReportContent sampleContent() {
        ReportContent c = new ReportContent();
        c.setTitle("年度调整报告");
        c.setPeriod("2026");
        c.setSourceRefs(Arrays.asList("公开招聘平台", "企业官网"));
        c.setTableHeaders(Arrays.asList("技能", "需求数"));
        c.setTableRows(Collections.singletonList(Arrays.asList("Java", "230")));
        return c;
    }

    /** 假导出器：只产出可识别字节，避免在编排测试中依赖真实 POI/PDFBox。 */
    private static class FakeExporter implements ReportExporter {
        private final ReportFormat format;
        private final boolean fail;
        FakeExporter(ReportFormat format, boolean fail) { this.format = format; this.fail = fail; }
        @Override public String format() { return format.name(); }
        @Override public String extension() { return format == ReportFormat.WORD ? "docx"
                : format == ReportFormat.EXCEL ? "xlsx" : "pdf"; }
        @Override public byte[] export(ReportContent content) {
            if (fail) throw new ReportExportException("模拟导出失败: " + format);
            return ("FAKE-" + format).getBytes(java.nio.charset.StandardCharsets.UTF_8);
        }
    }

    private static List<ReportExporter> exporters(boolean failWord) {
        return Arrays.asList(
                new FakeExporter(ReportFormat.WORD, failWord),
                new FakeExporter(ReportFormat.EXCEL, false),
                new FakeExporter(ReportFormat.PDF, false));
    }

    @Test
    void 生成三种格式全部落盘且状态DONE() throws Exception {
        File dir = Files.createTempDirectory("m5-report-ok").toFile();
        ReportRepository repo = new InMemoryReportRepository();
        List<ReportEvent> events = new ArrayList<>();
        ReportEventPublisher publisher = events::add;
        ReportGenerationService service = new ReportGenerationService(
                repo, exporters(false), publisher, dir.getAbsolutePath());

        Report report = service.generate("年度调整报告", "ANNUAL", "2026",
                sampleContent(), 100L);

        assertEquals(ReportStatus.DONE, report.getStatus());
        assertEquals(3, report.getFileUrls().size(), "三种格式应全部生成");
        for (String path : report.getFileUrls().values()) {
            assertTrue(new File(dir, path).isFile(), "文件应真实落盘: " + path);
            assertTrue(new File(dir, path).length() > 0, "文件不应为空");
        }
        assertEquals(1, events.size(), "生成后应发布一次事件");
        assertEquals(report.getId(), events.get(0).getReportId());
    }

    @Test
    void inv11_来源链路写入报告可追溯() throws Exception {
        File dir = Files.createTempDirectory("m5-report-trace").toFile();
        ReportGenerationService service = new ReportGenerationService(
                new InMemoryReportRepository(), exporters(false), e -> {}, dir.getAbsolutePath());

        Report report = service.generate("年度调整报告", "ANNUAL", "2026",
                sampleContent(), 100L);

        assertNotNull(report.getSourceRef(), "INV-11 报告必须携带来源链路");
        assertTrue(report.getSourceRef().contains("公开招聘平台"));
        assertTrue(report.getSourceRef().contains("企业官网"));
    }

    @Test
    void 导出失败显式状态FAILED且记录原因() throws Exception {
        File dir = Files.createTempDirectory("m5-report-fail").toFile();
        ReportGenerationService service = new ReportGenerationService(
                new InMemoryReportRepository(), exporters(true), e -> {}, dir.getAbsolutePath());

        Report report = service.generate("年度调整报告", "ANNUAL", "2026",
                sampleContent(), 100L);

        assertEquals(ReportStatus.FAILED, report.getStatus(), "失败必须显式暴露");
        assertNotNull(report.getFailMessage(), "失败应记录原因");
        assertTrue(report.getFailMessage().contains("模拟导出失败"));
        assertTrue(report.getFileUrls() == null || report.getFileUrls().isEmpty(),
                "失败不应残留损坏文件地址");
    }

    @Test
    void 仓储按ID查询与列表() throws Exception {
        File dir = Files.createTempDirectory("m5-report-repo").toFile();
        ReportRepository repo = new InMemoryReportRepository();
        ReportGenerationService service = new ReportGenerationService(
                repo, exporters(false), e -> {}, dir.getAbsolutePath());
        Report r1 = service.generate("报告1", "ANNUAL", "2026", sampleContent(), 1L);
        Report r2 = service.generate("报告2", "ANNUAL", "2025", sampleContent(), 1L);

        assertNotNull(repo.findById(r1.getId()));
        assertEquals(2, repo.findAll().size());
        assertEquals(1, repo.findByPeriod("2025").size());
    }

    @Test
    void 下载服务返回字节且文件缺失显式失败() throws Exception {
        File dir = Files.createTempDirectory("m5-report-download").toFile();
        ReportRepository repo = new InMemoryReportRepository();
        ReportGenerationService gen = new ReportGenerationService(
                repo, exporters(false), e -> {}, dir.getAbsolutePath());
        Report report = gen.generate("报告", "ANNUAL", "2026", sampleContent(), 1L);

        com.njivt.talent.report.service.ReportDownloadService download =
                new com.njivt.talent.report.service.ReportDownloadService(repo, dir.getAbsolutePath());
        byte[] bytes = download.download(report.getId(), ReportFormat.WORD);
        assertTrue(bytes.length > 0);

        assertThrows(IllegalArgumentException.class,
                () -> download.download(999L, ReportFormat.WORD), "不存在的报告应显式失败");
        assertThrows(IllegalArgumentException.class,
                () -> download.download(report.getId(), null), "格式缺失应显式失败");
    }
}
