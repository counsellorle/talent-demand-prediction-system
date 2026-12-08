package com.njivt.talent.report.config;

import com.njivt.talent.prediction.service.AsyncTaskService;
import com.njivt.talent.report.auth.ApiKeyAuthFilter;
import com.njivt.talent.report.auth.ApiKeyAuthProperties;
import com.njivt.talent.report.event.ReportEvent;
import com.njivt.talent.report.event.ReportEventPublisher;
import com.njivt.talent.report.export.ExcelExporter;
import com.njivt.talent.report.export.PdfExporter;
import com.njivt.talent.report.export.ReportExporter;
import com.njivt.talent.report.export.WordExporter;
import com.njivt.talent.report.repository.InMemoryReportRepository;
import com.njivt.talent.report.repository.ReportRepository;
import com.njivt.talent.report.service.ReportDownloadService;
import com.njivt.talent.report.service.ReportGenerationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Arrays;
import java.util.List;

/**
 * M5 报告域装配。
 * - 导出器：Word/Excel/PDF 三种（D-07）；PDF 字体路径可配置（app.report.font-path，默认探测中文字体）；
 * - 输出目录：项目内 .cache/reports（不落 C 盘）；
 * - 事件发布：默认日志实现（RocketMQ 薄适配点，ADR-07）；
 * - 进度：复用 prediction 域 AsyncTaskService（GET /tasks/{id} 可轮询）。
 */
@Configuration
public class ReportConfig {

    private static final Logger log = LoggerFactory.getLogger(ReportConfig.class);

    @Bean
    @ConditionalOnProperty(name = "app.persistence", havingValue = "jdbc")
    public ReportRepository jdbcReportRepository(org.springframework.jdbc.core.JdbcTemplate jdbcTemplate) {
        return new com.njivt.talent.report.repository.JdbcReportRepository(jdbcTemplate);
    }

    @Bean
    @ConditionalOnProperty(name = "app.persistence", havingValue = "memory", matchIfMissing = true)
    public ReportRepository reportRepositoryM5() {
        return new InMemoryReportRepository();
    }

    /**
     * T-052（P1 修订）：外部 API 鉴权过滤器（开关默认关闭，生产通过配置开启）。
     *
     * <p>必须排在 JwtAuthFilter（order = HIGHEST_PRECEDENCE+20）之前：
     * 外部调用只带 X-API-Key、不带 Bearer，若 JWT 先拦就永远进不来（AC-26 不成立）。
     * 通过 FilterRegistrationBean 注册时类上的 @Order 不生效，这里显式设 order。</p>
     */
    @Bean
    public FilterRegistrationBean<ApiKeyAuthFilter> apiKeyAuthFilter(ApiKeyAuthProperties props) {
        FilterRegistrationBean<ApiKeyAuthFilter> reg = new FilterRegistrationBean<>();
        reg.setFilter(new ApiKeyAuthFilter(props));
        reg.addUrlPatterns("/api/v1/*");
        reg.setName("apiKeyAuthFilter");
        reg.setOrder(org.springframework.core.Ordered.HIGHEST_PRECEDENCE + 10);
        return reg;
    }

    @Bean
    public List<ReportExporter> reportExporters(
            @Value("${app.report.font-path:}") String fontPath) {
        String fp = fontPath == null || fontPath.trim().isEmpty() ? null : fontPath.trim();
        PdfExporter pdf = fp == null ? new PdfExporter() : new PdfExporter(fp);
        String resolved = pdf.resolvedFontPathOrNull();
        if (resolved == null) {
            log.warn("未检测到中文字体，PDF 导出将在运行时显式失败（请配置 app.report.font-path）");
        } else {
            log.info("PDF 中文字体: {}", resolved);
        }
        return Arrays.asList(new WordExporter(), new ExcelExporter(), pdf);
    }

    /** 事件发布器：默认日志实现（未来替换为 RocketMQ 发布器即可，编排不变）。 */
    @Bean
    public ReportEventPublisher reportEventPublisher() {
        return event -> log.info("报告事件: reportId={}, period={}, status={}",
                event.getReportId(), event.getPeriod(), event.getStatus());
    }

    @Bean
    public ReportGenerationService reportGenerationService(
            ReportRepository repo, List<ReportExporter> exporters,
            ReportEventPublisher publisher, AsyncTaskService asyncTasks,
            @Value("${app.report.output-dir:.cache/reports}") String outputDir) {
        ReportGenerationService service = new ReportGenerationService(repo, exporters, publisher, outputDir);
        service.setAsyncTasks(asyncTasks);
        return service;
    }

    @Bean
    public ReportDownloadService reportDownloadService(
            ReportRepository repo,
            @Value("${app.report.output-dir:.cache/reports}") String outputDir) {
        return new ReportDownloadService(repo, outputDir);
    }
    // ReportController 由 @RestController 组件扫描注册，此处不再重复声明 @Bean。
}
