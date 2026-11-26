package com.njivt.talent.common.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.njivt.talent.ai.validation.AiResultValidator;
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

    @Bean
    public AiResultValidator aiResultValidator(ObjectMapper mapper) {
        return new AiResultValidator(mapper);
    }
}
