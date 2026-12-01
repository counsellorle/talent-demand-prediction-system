package com.njivt.talent.curriculum;

import com.njivt.talent.curriculum.web.AdjustmentController;
import com.njivt.talent.curriculum.web.CourseUpdateController;
import com.njivt.talent.curriculum.web.CurriculumController;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * M4 Spring 上下文装配验证：确认 curriculum 域 Bean 无冲突、可注入（含接入 SkillTagRepository 的门面）。
 * 排除 DataSource/Flyway/MyBatis/JDBC 指标自动配置，仅验证新增 Bean 装配正确性。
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
class CurriculumContextTest {

    @Autowired private CurriculumController curriculumController;
    @Autowired private CourseUpdateController courseUpdateController;
    @Autowired private AdjustmentController adjustmentController;

    @Test
    void curriculumBeansWired() {
        assertNotNull(curriculumController);
        assertNotNull(courseUpdateController);
        assertNotNull(adjustmentController);
    }
}
