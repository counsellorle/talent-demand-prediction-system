package com.njivt.talent.common.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.njivt.talent.ai.gateway.RetryPolicy;
import com.njivt.talent.ai.validation.AiResultValidator;
import com.njivt.talent.governance.repository.InMemoryQualityRepository;
import com.njivt.talent.governance.repository.QualityRepository;
import com.njivt.talent.governance.service.QualityGateService;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestTemplate;

import java.time.Duration;

@Configuration
@EnableConfigurationProperties(AppProperties.class)
public class AppConfig {

    @Bean
    public RestTemplate restTemplate(RestTemplateBuilder builder, AppProperties props) {
        return builder
                .setConnectTimeout(Duration.ofMillis(props.getAiService().getTimeoutMs()))
                .setReadTimeout(Duration.ofMillis(props.getAiService().getTimeoutMs()))
                .build();
    }

    /** T-020：max-retries 为重试次数，总尝试次数 = 1 + 重试次数。 */
    @Bean
    public RetryPolicy retryPolicy(AppProperties props) {
        return new RetryPolicy(1 + props.getAiService().getMaxRetries());
    }

    @Bean
    public AiResultValidator aiResultValidator(ObjectMapper mapper) {
        return new AiResultValidator(mapper);
    }

    /** M1 质量门禁装配：内存仓储，后续替换为 MyBatis 实现（db-design.md V3）。 */
    @Bean
    public QualityRepository qualityRepository() {
        return new InMemoryQualityRepository();
    }

    @Bean
    public QualityGateService qualityGateService(QualityRepository repository) {
        return new QualityGateService(repository);
    }
}
