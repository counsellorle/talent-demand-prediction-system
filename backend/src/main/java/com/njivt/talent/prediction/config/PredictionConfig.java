package com.njivt.talent.prediction.config;

import com.njivt.talent.ai.AiService;
import com.njivt.talent.prediction.repository.AsyncTaskRepository;
import com.njivt.talent.prediction.repository.InMemoryAsyncTaskRepository;
import com.njivt.talent.prediction.repository.InMemoryModelEvaluationRepository;
import com.njivt.talent.prediction.repository.InMemoryPredictionResultRepository;
import com.njivt.talent.prediction.repository.ModelEvaluationRepository;
import com.njivt.talent.prediction.repository.PredictionResultRepository;
import com.njivt.talent.prediction.service.AsyncTaskService;
import com.njivt.talent.prediction.service.ExtractionEventConsumer;
import com.njivt.talent.prediction.service.ModelEvaluationService;
import com.njivt.talent.prediction.service.PredictionDashboardService;
import com.njivt.talent.prediction.service.PredictionOrchestrationService;
import com.njivt.talent.prediction.service.WarningService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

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

    @Bean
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
