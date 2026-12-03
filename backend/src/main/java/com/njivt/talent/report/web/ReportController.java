package com.njivt.talent.report.web;

import com.njivt.talent.common.log.TraceContext;
import com.njivt.talent.common.response.ApiResponse;
import com.njivt.talent.report.domain.Report;
import com.njivt.talent.report.domain.ReportContent;
import com.njivt.talent.report.domain.ReportFormat;
import com.njivt.talent.report.domain.ReportStatus;
import com.njivt.talent.report.service.ReportDownloadService;
import com.njivt.talent.report.service.ReportGenerationService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.List;

/**
 * M5 / T-045/T-049 / REQ-16 / AC-22：报告生成与下载 API。
 * POST /reports 生成（202 Accepted，返回 taskId+reportId）；
 * GET /reports/{id}/download?format=WORD|EXCEL|PDF 下载；失败显式不返回损坏文件。
 */
@RestController
@RequestMapping("/api/v1/reports")
public class ReportController {

    private final ReportGenerationService generation;
    private final ReportDownloadService download;

    public ReportController(ReportGenerationService generation, ReportDownloadService download) {
        this.generation = generation;
        this.download = download;
    }

    /** T-045：触发报告生成（异步任务语义，202 Accepted）。 */
    @PostMapping
    public ResponseEntity<ApiResponse<SubmitResult>> generate(@RequestBody GenerateRequest req) {
        if (req == null || req.getReportName() == null || req.getReportName().trim().isEmpty()) {
            return ResponseEntity.badRequest().body(
                    ApiResponse.fail("E400", "报告名称不能为空", TraceContext.get()));
        }
        ReportContent content = buildContent(req);
        Report report = generation.generate(req.getReportName(), req.getReportType(),
                req.getPeriod(), content, req.getGeneratedBy());
        SubmitResult result = new SubmitResult(generation.taskIdOf(report.getId()),
                report.getId(), report.getStatus().name());
        return ResponseEntity.accepted().body(ApiResponse.ok(result, TraceContext.get()));
    }

    /** T-049：下载报告；格式非法/报告不存在/生成失败均显式错误。 */
    @GetMapping("/{id}/download")
    public ResponseEntity<?> download(@PathVariable Long id,
                                      @RequestParam(name = "format") String formatName) {
        final ReportFormat format;
        try {
            format = ReportFormat.parse(formatName);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(ApiResponse.fail("E400", e.getMessage(), TraceContext.get()));
        }
        try {
            byte[] bytes = download.download(id, format);
            MediaType type = format == ReportFormat.PDF ? MediaType.APPLICATION_PDF
                    : format == ReportFormat.EXCEL
                    ? MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
                    : MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.wordprocessingml.document");
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION,
                            "attachment; filename*=UTF-8''" + urlEncode(download.fileName(id, format)))
                    .contentType(type)
                    .body(bytes);
        } catch (IllegalArgumentException e) {
            String code = e.getMessage() != null && e.getMessage().contains("不存在") ? "E404" : "E400";
            return ResponseEntity.status(code.equals("E404") ? 404 : 400)
                    .body(ApiResponse.fail(code, e.getMessage(), TraceContext.get()));
        }
    }

    /** 报告列表查询（便于前端查看生成状态与来源链路）。 */
    @GetMapping
    public ApiResponse<?> list(@RequestParam(required = false) String period) {
        return ApiResponse.ok(period == null ? generation.listAll() : generation.listByPeriod(period),
                TraceContext.get());
    }

    private static ReportContent buildContent(GenerateRequest req) {
        ReportContent content = new ReportContent();
        content.setTitle(req.getReportName());
        content.setPeriod(req.getPeriod());
        content.setSourceRefs(req.getSourceRefs() == null ? new ArrayList<>() : req.getSourceRefs());

        ReportContent.Section section = new ReportContent.Section();
        section.setHeading("报告摘要");
        List<String> paragraphs = new ArrayList<>();
        if (req.getSummary() != null && !req.getSummary().trim().isEmpty()) {
            paragraphs.add(req.getSummary());
        }
        if (req.getSourceRefs() == null || req.getSourceRefs().isEmpty()) {
            paragraphs.add("数据来源未提供，报告来源链路不完整（INV-11）。");
        }
        section.setParagraphs(paragraphs);
        List<ReportContent.Section> sections = new ArrayList<>();
        sections.add(section);
        content.setSections(sections);

        content.setTableHeaders(req.getTableHeaders() == null ? new ArrayList<>() : req.getTableHeaders());
        content.setTableRows(req.getTableRows() == null ? new ArrayList<>() : req.getTableRows());
        return content;
    }

    private static String urlEncode(String s) {
        try { return java.net.URLEncoder.encode(s, "UTF-8").replace("+", "%20"); }
        catch (Exception e) { return "report"; }
    }

    /** 生成请求 DTO。 */
    public static class GenerateRequest {
        private String reportName;
        private String reportType;
        private String period;
        private String summary;
        private List<String> sourceRefs;
        private List<String> tableHeaders;
        private List<List<String>> tableRows;
        private Long generatedBy;

        public String getReportName() { return reportName; }
        public void setReportName(String v) { reportName = v; }
        public String getReportType() { return reportType; }
        public void setReportType(String v) { reportType = v; }
        public String getPeriod() { return period; }
        public void setPeriod(String v) { period = v; }
        public String getSummary() { return summary; }
        public void setSummary(String v) { summary = v; }
        public List<String> getSourceRefs() { return sourceRefs; }
        public void setSourceRefs(List<String> v) { sourceRefs = v; }
        public List<String> getTableHeaders() { return tableHeaders; }
        public void setTableHeaders(List<String> v) { tableHeaders = v; }
        public List<List<String>> getTableRows() { return tableRows; }
        public void setTableRows(List<List<String>> v) { tableRows = v; }
        public Long getGeneratedBy() { return generatedBy; }
        public void setGeneratedBy(Long v) { generatedBy = v; }
    }

    /** 提交结果：taskId 与 reportId 一一对应，进度经 GET /tasks/{id} 查询。 */
    public static class SubmitResult {
        private final Long taskId;
        private final Long reportId;
        private final String status;
        public SubmitResult(Long taskId, Long reportId, String status) {
            this.taskId = taskId; this.reportId = reportId; this.status = status;
        }
        public Long getTaskId() { return taskId; }
        public Long getReportId() { return reportId; }
        public String getStatus() { return status; }
    }
}
