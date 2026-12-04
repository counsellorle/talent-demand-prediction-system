package com.njivt.talent.ai.settings;

import com.njivt.talent.common.config.AppProperties;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * AI 配置域装配（M9）。
 *
 * <p>有 JdbcTemplate 时配置与用量落库（APP_PERSISTENCE=jdbc，生产）；
 * 无库时落内存并以环境变量作为初始配置（测试/联调），保证两种模式行为一致。</p>
 */
@Configuration
public class AiSettingsConfig {

    @Bean
    public AiSettingsService aiSettingsService(ObjectProvider<JdbcTemplate> jdbcProvider, AppProperties props) {
        return new AiSettingsService(jdbcProvider.getIfAvailable(), props);
    }
}
