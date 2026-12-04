package com.njivt.talent.insight;

import com.njivt.talent.insight.service.OverviewService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * 洞察聚合装配。
 * JdbcTemplate 用 ObjectProvider 取：内存模式（APP_PERSISTENCE=memory）没有数据源，
 * 此时服务返回 available=false 并说明原因，而不是让应用启动失败。
 */
@Configuration
public class InsightConfig {

    @Bean
    public OverviewService overviewService(ObjectProvider<JdbcTemplate> jdbcProvider) {
        return new OverviewService(jdbcProvider.getIfAvailable());
    }
}
