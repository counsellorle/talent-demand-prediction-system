package com.njivt.talent.report;

import com.njivt.talent.report.export.ReportExporter;
import com.njivt.talent.report.service.ReportGenerationService;
import com.njivt.talent.report.web.ReportController;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * M5 Spring 上下文装配验证：报告域 Bean 无冲突、三导出器就绪、任务进度可登记。
 * 排除 DataSource/Flyway/MyBatis/JDBC 指标自动配置（需真实库，由 SmokeTest 覆盖）。
 */
@SpringBootTest(properties = {
        "spring.autoconfigure.exclude="
                + "org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration,"
                + "org.springframework.boot.autoconfigure.flyway.FlywayAutoConfiguration,"
                + "com.baomidou.mybatisplus.autoconfigure.MybatisPlusAutoConfiguration,"
                + "org.springframework.boot.actuate.autoconfigure.metrics.jdbc.DataSourceMetricsExportAutoConfiguration"
})
@TestPropertySource(properties = {
        "app.jwt.secret=test-secret-for-context-load",
        "app.ai-service.api-key=test-key",
        "app.ai-service.llm-gateway-url=http://localhost:9999/v1",
        "app.vector.store=memory",
        "app.report.output-dir=.cache/tmp/report-context-test"
})
class ReportContextTest {

    @Autowired private ReportController reportController;
    @Autowired private ReportGenerationService generationService;
    @Autowired private List<ReportExporter> exporters;

    @Test
    void reportBeansWired() {
        assertNotNull(reportController);
        assertNotNull(generationService);
        assertEquals(3, exporters.size(), "应装配 Word/Excel/PDF 三种导出器");
    }
}
