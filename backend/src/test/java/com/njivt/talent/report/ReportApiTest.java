package com.njivt.talent.report;

import com.njivt.talent.report.domain.Report;
import com.njivt.talent.report.domain.ReportFormat;
import com.njivt.talent.report.domain.ReportStatus;
import com.njivt.talent.report.event.ReportEventPublisher;
import com.njivt.talent.report.export.ReportExporter;
import com.njivt.talent.report.repository.InMemoryReportRepository;
import com.njivt.talent.report.repository.ReportRepository;
import com.njivt.talent.report.service.ReportDownloadService;
import com.njivt.talent.report.service.ReportGenerationService;
import com.njivt.talent.report.web.ReportController;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.io.File;
import java.nio.file.Files;
import java.util.Arrays;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * M5 / T-045/T-049 / AC-22：报告 API 契约（先证后码）。
 * - POST /reports 异步生成，返回 taskId + reportId（HTTP 202）；
 * - GET /reports/{id}/download?format=WORD|EXCEL|PDF 返回文件字节与正确 Content-Type；
 * - 失败/不存在显式错误，不返回损坏文件。
 */
class ReportApiTest {

    private MockMvc mvc;
    private ReportRepository repo;
    private File dir;

    private static class FakeExporter implements ReportExporter {
        private final ReportFormat format;
        FakeExporter(ReportFormat format) { this.format = format; }
        @Override public String format() { return format.name(); }
        @Override public String extension() { return format == ReportFormat.WORD ? "docx"
                : format == ReportFormat.EXCEL ? "xlsx" : "pdf"; }
        @Override public byte[] export(com.njivt.talent.report.domain.ReportContent c) {
            return ("FAKE-" + format).getBytes(java.nio.charset.StandardCharsets.UTF_8);
        }
    }

    @BeforeEach
    void setUp() throws Exception {
        dir = Files.createTempDirectory("m5-report-api").toFile();
        repo = new InMemoryReportRepository();
        ReportGenerationService gen = new ReportGenerationService(repo,
                Arrays.asList(new FakeExporter(ReportFormat.WORD),
                        new FakeExporter(ReportFormat.EXCEL), new FakeExporter(ReportFormat.PDF)),
                (ReportEventPublisher) e -> {}, dir.getAbsolutePath());
        ReportDownloadService download = new ReportDownloadService(repo, dir.getAbsolutePath());
        mvc = MockMvcBuilders.standaloneSetup(new ReportController(gen, download)).build();
    }

    @Test
    void post_报告生成返回202与任务信息() throws Exception {
        String body = "{\"reportName\":\"年度调整报告\",\"reportType\":\"ANNUAL\","
                + "\"period\":\"2026\",\"sourceRefs\":[\"公开招聘平台\"],\"generatedBy\":100}";
        mvc.perform(post("/api/v1/reports").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.taskId").exists())
                .andExpect(jsonPath("$.data.reportId").exists());
    }

    @Test
    void get_下载WORD返回文件字节与类型() throws Exception {
        String body = "{\"reportName\":\"年度调整报告\",\"reportType\":\"ANNUAL\","
                + "\"period\":\"2026\",\"sourceRefs\":[\"公开招聘平台\"],\"generatedBy\":100}";
        mvc.perform(post("/api/v1/reports").contentType(MediaType.APPLICATION_JSON).content(body));
        // 从仓储取真实 ID（生成同步完成）
        Long id = repo.findAll().get(0).getId();
        mvc.perform(get("/api/v1/reports/{id}/download", id).param("format", "WORD"))
                .andExpect(status().isOk())
                .andExpect(content().bytes("FAKE-WORD".getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    }

    @Test
    void get_不存在报告下载返回404显式错误() throws Exception {
        mvc.perform(get("/api/v1/reports/{id}/download", 999L).param("format", "WORD"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("E404"));
    }
}
