package com.njivt.talent.collection;

import com.njivt.talent.collection.repository.CollectionTaskRepository;
import com.njivt.talent.collection.repository.InMemoryCollectionTaskRepository;
import com.njivt.talent.collection.service.CollectionExecutionService;
import com.njivt.talent.collection.service.CollectionTaskService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * M1 采集域装配。当前使用内存仓储（无 MySQL 环境可验证业务逻辑）；
 * 后续接入 MyBatis-Plus 时替换 CollectionTaskRepository Bean 实现即可，服务层不变。
 */
@Configuration
public class CollectionConfig {

    @Bean
    public CollectionTaskRepository collectionTaskRepository() {
        return new InMemoryCollectionTaskRepository();
    }

    @Bean
    public CollectionTaskService collectionTaskService(CollectionTaskRepository repository) {
        return new CollectionTaskService(repository);
    }

    @Bean
    public CollectionExecutionService collectionExecutionService() {
        return new CollectionExecutionService();
    }
}
