package com.njivt.talent.ai.tag;

import com.njivt.talent.ai.tag.repository.SkillTagRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * T-027 标签模块装配。仓储由条件注解选择内存/JDBC 实现，此处只装配服务。
 */
@Configuration
public class TagConfig {

    @Bean
    public SkillTagService skillTagService(SkillTagRepository repository) {
        return new SkillTagService(repository);
    }
}
