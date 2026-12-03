package com.njivt.talent.prediction.config;

import com.njivt.talent.ai.AiService;
import com.njivt.talent.prediction.repository.AsyncTaskRepository;
import com.njivt.talent.prediction.repository.InMemoryAsyncTaskRepository;
import com.njivt.talent.prediction.repository.InMemoryModelEvaluationRepository;
import com.njivt.talent.prediction.repository.InMemoryPredictionResultRepository;
import com.njivt.talent.prediction.repository.JdbcAsyncTaskRepository;
import com.njivt.talent.prediction.repository.JdbcModelEvaluationRepository;
import com.njivt.talent.prediction.repository.JdbcPredictionResultRepository;
import com.njivt.talent.prediction.repository.ModelEvaluationRepository;
import com.njivt.talent.prediction.repository.PredictionResultRepository;
import com.njivt.talent.prediction.service.AsyncTaskService;
import com.njivt.talent.prediction.service.ExtractionEventConsumer;
import com.njivt.talent.prediction.service.ModelEvaluationService;
import com.njivt.talent.prediction.service.PredictionDashboardService;
import com.njivt.talent.prediction.service.PredictionOrchestrationService;
import com.njivt.talent.prediction.service.WarningService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * M3 预测域装配。仓储用内存实现（无 MySQL 环境可验证业务逻辑）；
 * 后续替换 MyBatis 实现即可，服务层与控制器不变。
 */
@Configuration
public class PredictionConfig {

    /** 把 ai 模块门面适配为编排服务的解读接口（ADR-02 模块内 Bean 调用）。 */
    @Bean
    public PredictionOrchestrationService.AiInterpreter predictionAiInterpreter(final AiService aiService) {
        return new PredictionOrchestrationService.AiInterpreter() {
            @Override
            public String interpret(String dimension, String statisticsJson) {
                // 复用 AiService.predict：prompts/prediction_conclusion 模板，
                // 数值来自 statisticsJson（确定性统计），大模型只做解读（ADR-03）。
                // 模型标识与 PredictionOrchestrationService 保持一致，供模板 model_version 与 limitations 使用。
                return aiService.predict("人才需求预测", dimension, statisticsJson,
                        "DEFAULT_TREND_MODEL/v1").toString();
            }
        };
    }

    /**
     * 仓储实现按 app.persistence 切换：
     * - jdbc：写入 MySQL，重启不丢（生产默认，deploy 中显式设置）；
     * - memory：进程内存储，保证单元/上下文测试零数据库依赖。
     * 两个 Bean 的装配条件互斥，服务层只依赖接口。
     */
    @Bean
    @ConditionalOnProperty(name = "app.persistence", havingValue = "jdbc")
    public PredictionResultRepository jdbcPredictionResultRepository(JdbcTemplate jdbcTemplate) {
        return new JdbcPredictionResultRepository(jdbcTemplate);
    }

    @Bean
    @ConditionalOnProperty(name = "app.persistence", havingValue = "memory", matchIfMissing = true)
    public PredictionResultRepository predictionResultRepository() {
        return new InMemoryPredictionResultRepository();
    }

    @Bean
    public PredictionOrchestrationService predictionOrchestrationService(
            PredictionOrchestrationService.AiInterpreter interpreter,
            PredictionResultRepository repository) {
        return new PredictionOrchestrationService(interpreter, repository);
    }

    @Bean
    @ConditionalOnProperty(name = "app.persistence", havingValue = "jdbc")
    public AsyncTaskRepository jdbcAsyncTaskRepository(JdbcTemplate jdbcTemplate) {
        return new JdbcAsyncTaskRepository(jdbcTemplate);
    }

    @Bean
    @ConditionalOnProperty(name = "app.persistence", havingValue = "memory", matchIfMissing = true)
    public AsyncTaskRepository asyncTaskRepository() {
        return new InMemoryAsyncTaskRepository();
    }

    @Bean
    public AsyncTaskService asyncTaskService(AsyncTaskRepository repository) {
        return new AsyncTaskService(repository);
    }

    /**
     * T-032 / OPEN-07：预警阈值可配置（app.prediction.warning-threshold，默认 8%）。
     * 留空则保持未配置状态，接口显式返回"阈值未配置"，不臆造预警。
     */
    @Bean
    public WarningService warningService(
            @org.springframework.beans.factory.annotation.Value("${app.prediction.warning-threshold:}") String threshold) {
        WarningService service = new WarningService();
        if (threshold != null && !threshold.trim().isEmpty()) {
            try {
                service.setThreshold(Double.parseDouble(threshold.trim()));
            } catch (NumberFormatException e) {
                throw new IllegalStateException("app.prediction.warning-threshold 非数值: " + threshold, e);
            }
        }
        return service;
    }

    @Bean
    @ConditionalOnProperty(name = "app.persistence", havingValue = "jdbc")
    public ModelEvaluationRepository jdbcModelEvaluationRepository(JdbcTemplate jdbcTemplate) {
        return new JdbcModelEvaluationRepository(jdbcTemplate);
    }

    @Bean
    @ConditionalOnProperty(name = "app.persistence", havingValue = "memory", matchIfMissing = true)
    public ModelEvaluationRepository modelEvaluationRepository() {
        return new InMemoryModelEvaluationRepository();
    }

    @Bean
    public ModelEvaluationService modelEvaluationService(ModelEvaluationRepository repository) {
        return new ModelEvaluationService(repository);
    }

    @Bean
    public PredictionDashboardService predictionDashboardService(
            PredictionResultRepository repository, WarningService warningService) {
        return new PredictionDashboardService(repository, warningService);
    }

    @Bean
    public ExtractionEventConsumer extractionEventConsumer() {
        return new ExtractionEventConsumer();
    }
}
