package com.njivt.talent.prediction;

import com.njivt.talent.prediction.web.PredictionController;
import com.njivt.talent.prediction.web.TaskController;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * M3 Spring 上下文装配验证：确认 prediction 域 Bean 无冲突、可注入。
 * 排除 DataSource/Flyway/MyBatis/JDBC 指标自动配置（它们需真实库，由真实库测试覆盖），
 * 仅验证 M3 新增 Bean 的装配正确性。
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
        "app.vector.store=memory"
})
class PredictionContextTest {

    @Autowired private PredictionController predictionController;
    @Autowired private TaskController taskController;

    @Test
    void predictionBeansWired() {
        assertNotNull(predictionController);
        assertNotNull(taskController);
    }
}
