package com.njivt.talent.ai.tag;

import com.njivt.talent.ai.tag.repository.InMemorySkillTagRepository;
import com.njivt.talent.ai.tag.repository.JdbcSkillTagRepository;
import com.njivt.talent.ai.tag.repository.SkillTagRepository;
import com.njivt.talent.ai.tag.service.JdbcSkillEvidenceRepository;
import com.njivt.talent.ai.tag.service.SkillEvidenceRepository;
import com.njivt.talent.ai.tag.service.SkillTagAggregationService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.Collections;

/**
 * T-027 标签模块装配。
 * 仓储按 app.persistence 切换：jdbc 落库（标签跨重启留存，知识点映射才有依据）/ memory 供无库环境与测试。
 * 证据来源同样分模式：jdbc 从 skill 表聚合，memory 返回空（映射服务会如实报告"无数据"）。
 */
@Configuration
public class TagConfig {

    @Bean
    @ConditionalOnProperty(name = "app.persistence", havingValue = "jdbc")
    public SkillTagRepository jdbcSkillTagRepository(JdbcTemplate jdbcTemplate) {
        return new JdbcSkillTagRepository(jdbcTemplate);
    }

    @Bean
    @ConditionalOnProperty(name = "app.persistence", havingValue = "memory", matchIfMissing = true)
    public SkillTagRepository inMemorySkillTagRepository() {
        return new InMemorySkillTagRepository();
    }

    @Bean
    @ConditionalOnProperty(name = "app.persistence", havingValue = "jdbc")
    public SkillEvidenceRepository jdbcSkillEvidenceRepository(JdbcTemplate jdbcTemplate) {
        return new JdbcSkillEvidenceRepository(jdbcTemplate);
    }

    @Bean
    @ConditionalOnProperty(name = "app.persistence", havingValue = "memory", matchIfMissing = true)
    public SkillEvidenceRepository emptySkillEvidenceRepository() {
        return Collections::emptyMap;
    }

    @Bean
    public SkillTagAggregationService skillTagAggregationService(
            SkillTagRepository repository, SkillEvidenceRepository evidence,
            @Value("${app.collection.default-channel:公开招聘数据集}") String channel) {
        return new SkillTagAggregationService(repository, evidence, channel);
    }

    @Bean
    public SkillTagService skillTagService(SkillTagRepository repository) {
        return new SkillTagService(repository);
    }
}
