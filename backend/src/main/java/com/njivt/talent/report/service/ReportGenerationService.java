package com.njivt.talent.report.service;

import com.njivt.talent.report.domain.Report;
import com.njivt.talent.report.domain.ReportContent;
import com.njivt.talent.report.domain.ReportStatus;
import com.njivt.talent.report.event.ReportEvent;
import com.njivt.talent.report.event.ReportEventPublisher;
import com.njivt.talent.report.export.ReportExporter;
import com.njivt.talent.report.repository.ReportRepository;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * T-045 / AC-22：报告生成编排（ADR-07 薄领域层）。
 * - 汇总内容 → 三格式导出 → 落盘 → 状态 DONE + 来源链路（INV-11）；
 * - 任一格式导出失败：状态 FAILED + failMessage，清理已落盘文件，不返回损坏文件（失败显式）；
 * - 生成后发布事件（RocketMQ 适配点）。
 */
public class ReportGenerationService {

    private final ReportRepository repository;
    private final List<ReportExporter> exporters;
    private final ReportEventPublisher publisher;
    private final String outputDir;

    /** 可选：异步任务进度登记（装配层注入；测试四参构造不依赖）。 */
    private com.njivt.talent.prediction.service.AsyncTaskService asyncTasks;
    private final Map<Long, Long> taskIds = new LinkedHashMap<>();

    public void setAsyncTasks(com.njivt.talent.prediction.service.AsyncTaskService asyncTasks) {
        this.asyncTasks = asyncTasks;
    }

    /** 报告对应的任务 ID（供 GET /tasks/{id} 进度轮询）。 */
    public Long taskIdOf(Long reportId) {
        Long t = taskIds.get(reportId);
        return t == null ? reportId : t;
    }

    public ReportGenerationService(ReportRepository repository, List<ReportExporter> exporters,
                                   ReportEventPublisher publisher, String outputDir) {
        this.repository = repository;
        this.exporters = exporters;
        this.publisher = publisher;
        this.outputDir = outputDir;
    }

    /** 生成报告：同步生成保证端到端可验证，异步任务由 API 层配合 AsyncTaskService 暴露进度。 */
    public Report generate(String reportName, String reportType, String period,
                           ReportContent content, Long generatedBy) {
        Report report = new Report();
        report.setReportName(reportName);
        report.setReportType(reportType);
        report.setPeriod(period);
        report.setStatus(ReportStatus.GENERATING);
        report.setGeneratedBy(generatedBy);
        report.setGeneratedAt(LocalDateTime.now());
        report.setSourceRef(joinSources(content)); // INV-11 来源链路
        report = repository.save(report);

        // 异步任务进度登记（可选）：报告 ID → taskId，供 GET /tasks/{id} 轮询
        if (asyncTasks != null) {
            com.njivt.talent.prediction.domain.AsyncTask task = asyncTasks.submit(
                    "REPORT", "REPORT#" + report.getId());
            taskIds.put(report.getId(), task.getId());
            asyncTasks.markRunning(task.getId());
            asyncTasks.updateProgress(task.getId(), 30);
        }

        Map<String, String> fileUrls = new LinkedHashMap<>();
        try {
            Path dir = Paths.get(outputDir, "report-" + report.getId());
            Files.createDirectories(dir);
            for (ReportExporter exporter : exporters) {
                byte[] bytes = exporter.export(content);
                if (bytes == null || bytes.length == 0) {
                    throw new IllegalStateException("导出器 " + exporter.format() + " 返回空内容");
                }
                String fileName = "report-" + report.getId() + "." + exporter.extension();
                Path file = dir.resolve(fileName);
                Files.write(file, bytes);
                fileUrls.put(exporter.format(), dir.getFileName() + "/" + fileName);
            }
            report.setFileUrls(fileUrls);
            report.setStatus(ReportStatus.DONE);
            report.setFailMessage(null);
            repository.save(report);
            if (asyncTasks != null) {
                asyncTasks.updateProgress(taskIdOf(report.getId()), 90);
                asyncTasks.markDone(taskIdOf(report.getId()));
            }
            publisher.publish(new ReportEvent(report.getId(), period, report.getStatus().name()));
            return report;
        } catch (Exception e) {
            // 失败显式：清理已落盘文件，不残留损坏输出
            for (String path : fileUrls.values()) {
                try { Files.deleteIfExists(Paths.get(outputDir, path)); } catch (Exception ignored) { }
            }
            report.setFileUrls(null);
            report.setStatus(ReportStatus.FAILED);
            report.setFailMessage(String.valueOf(e.getMessage()));
            repository.save(report);
            if (asyncTasks != null) asyncTasks.markFailed(taskIdOf(report.getId()), e.getMessage());
            publisher.publish(new ReportEvent(report.getId(), period, report.getStatus().name()));
            return report;
        }
    }

    /** 报告列表（供前端查询生成状态与来源链路）。 */
    public java.util.List<Report> listAll() { return repository.findAll(); }

    /** 按周期查询报告。 */
    public java.util.List<Report> listByPeriod(String period) { return repository.findByPeriod(period); }

    /** 来源链路去重保序（INV-11）。 */
    private static String joinSources(ReportContent content) {
        if (content == null || content.getSourceRefs() == null || content.getSourceRefs().isEmpty()) {
            return null;
        }
        java.util.LinkedHashSet<String> set = new java.util.LinkedHashSet<>(content.getSourceRefs());
        return String.join("、", set);
    }
}
