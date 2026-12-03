package com.njivt.talent.report.service;

import com.njivt.talent.report.domain.Report;
import com.njivt.talent.report.domain.ReportFormat;
import com.njivt.talent.report.domain.ReportStatus;
import com.njivt.talent.report.repository.ReportRepository;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * T-049 / AC-22：报告下载服务。
 * - 报告不存在 / 未生成完成 / 格式不支持 / 文件缺失均显式失败（IllegalArgumentException）；
 * - 绝不返回损坏文件或空字节冒充成功。
 */
public class ReportDownloadService {

    private final ReportRepository repository;
    private final String outputDir;

    public ReportDownloadService(ReportRepository repository, String outputDir) {
        this.repository = repository;
        this.outputDir = outputDir;
    }

    public byte[] download(Long reportId, ReportFormat format) {
        if (format == null) throw new IllegalArgumentException("报告格式不能为空");
        Report report = repository.findById(reportId);
        if (report == null) throw new IllegalArgumentException("报告不存在: " + reportId);
        if (report.getStatus() != ReportStatus.DONE || report.getFileUrls() == null) {
            throw new IllegalArgumentException("报告尚未生成完成或生成失败: " + reportId
                    + (report.getFailMessage() == null ? "" : "（" + report.getFailMessage() + "）"));
        }
        String relative = report.getFileUrls().get(format.name());
        if (relative == null) throw new IllegalArgumentException("报告未生成该格式: " + format);
        try {
            Path file = Paths.get(outputDir, relative);
            if (!Files.isRegularFile(file)) throw new IllegalArgumentException("报告文件缺失: " + relative);
            byte[] bytes = Files.readAllBytes(file);
            if (bytes.length == 0) throw new IllegalArgumentException("报告文件为空: " + relative);
            return bytes;
        } catch (java.io.IOException e) {
            throw new IllegalArgumentException("报告文件读取失败: " + e.getMessage(), e);
        }
    }

    /** 下载文件名（供 Content-Disposition）。 */
    public String fileName(Long reportId, ReportFormat format) {
        Report report = repository.findById(reportId);
        if (report == null) throw new IllegalArgumentException("报告不存在: " + reportId);
        String name = report.getReportName() == null ? "report" : report.getReportName();
        return name + "." + (format == ReportFormat.WORD ? "docx"
                : format == ReportFormat.EXCEL ? "xlsx" : "pdf");
    }
}
