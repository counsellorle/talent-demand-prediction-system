package com.njivt.talent.collection;

import com.njivt.talent.collection.adapter.CollectionAdapterRegistry;
import com.njivt.talent.collection.adapter.CollectionSourceAdapter;
import com.njivt.talent.collection.adapter.CsvDatasetAdapter;
import com.njivt.talent.collection.adapter.ExcelDatasetAdapter;
import com.njivt.talent.collection.adapter.HttpJsonFeedAdapter;
import com.njivt.talent.collection.adapter.RobotsGuard;
import com.njivt.talent.collection.repository.CollectionRunRepository;
import com.njivt.talent.collection.repository.CollectionTaskRepository;
import com.njivt.talent.collection.repository.InMemoryCollectionRunRepository;
import com.njivt.talent.collection.repository.InMemoryCollectionTaskRepository;
import com.njivt.talent.collection.repository.JdbcCollectionRunRepository;
import com.njivt.talent.collection.repository.JdbcCollectionTaskRepository;
import com.njivt.talent.collection.service.CollectionExecutionService;
import com.njivt.talent.collection.service.CollectionJobService;
import com.njivt.talent.collection.service.CollectionRunner;
import com.njivt.talent.collection.service.CollectionTaskService;
import com.njivt.talent.collection.service.JdbcCollectionRunner;
import com.njivt.talent.collection.service.UnavailableCollectionRunner;
import com.njivt.talent.prediction.service.PredictionOrchestrationService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * M1 采集域装配。
 * - 仓储按 app.persistence 切换：jdbc 落库（重启不丢）/ memory 供无库环境与测试；
 * - 适配器：Excel / CSV 数据集（离线合法数据）、HTTP JSON（主机白名单 + robots 检查）；
 * - 执行入口：jdbc 模式真抓取入库，memory 模式显式拒绝（不假装成功）。
 */
@Configuration
public class CollectionConfig {

    @Bean
    @ConditionalOnProperty(name = "app.persistence", havingValue = "jdbc")
    public CollectionTaskRepository jdbcCollectionTaskRepository(JdbcTemplate jdbcTemplate) {
        return new JdbcCollectionTaskRepository(jdbcTemplate);
    }

    @Bean
    @ConditionalOnProperty(name = "app.persistence", havingValue = "memory", matchIfMissing = true)
    public CollectionTaskRepository collectionTaskRepository() {
        return new InMemoryCollectionTaskRepository();
    }

    @Bean
    @ConditionalOnProperty(name = "app.persistence", havingValue = "jdbc")
    public CollectionRunRepository jdbcCollectionRunRepository(JdbcTemplate jdbcTemplate) {
        return new JdbcCollectionRunRepository(jdbcTemplate);
    }

    @Bean
    @ConditionalOnProperty(name = "app.persistence", havingValue = "memory", matchIfMissing = true)
    public CollectionRunRepository collectionRunRepository() {
        return new InMemoryCollectionRunRepository();
    }

    @Bean
    public CollectionTaskService collectionTaskService(CollectionTaskRepository repository) {
        return new CollectionTaskService(repository);
    }

    @Bean
    public CollectionExecutionService collectionExecutionService() {
        return new CollectionExecutionService();
    }

    /** robots 守卫：超时 5s，无法确认允许即拒绝（fail-closed）。 */
    @Bean
    public RobotsGuard robotsGuard() {
        return new RobotsGuard(5000);
    }

    /**
     * 适配器注册表。HTTP 数据源主机白名单取自 app.collection.allowed-hosts（逗号分隔），
     * 默认空 = 全部拒绝，避免"随手填个 URL 就能抓全网"。
     */
    @Bean
    public CollectionAdapterRegistry collectionAdapterRegistry(
            RobotsGuard robotsGuard,
            @Value("${app.collection.allowed-hosts:}") String allowedHosts,
            @Value("${app.collection.http-timeout-ms:10000}") int httpTimeoutMs) {
        Set<String> hosts = new HashSet<String>();
        if (allowedHosts != null && !allowedHosts.trim().isEmpty()) {
            for (String host : allowedHosts.split(",")) {
                String trimmed = host.trim();
                if (!trimmed.isEmpty()) {
                    hosts.add(trimmed);
                }
            }
        }
        List<CollectionSourceAdapter> adapters = Arrays.<CollectionSourceAdapter>asList(
                new ExcelDatasetAdapter(),
                new CsvDatasetAdapter(),
                new HttpJsonFeedAdapter(robotsGuard, hosts, httpTimeoutMs));
        return new CollectionAdapterRegistry(adapters);
    }

    @Bean
    @ConditionalOnProperty(name = "app.persistence", havingValue = "jdbc")
    public CollectionRunner jdbcCollectionRunner(CollectionTaskRepository taskRepository,
                                                 CollectionRunRepository runRepository,
                                                 CollectionAdapterRegistry adapterRegistry,
                                                 JdbcTemplate jdbcTemplate,
                                                 PlatformTransactionManager transactionManager,
                                                 PredictionOrchestrationService orchestration) {
        return new JdbcCollectionRunner(taskRepository, runRepository, adapterRegistry,
                jdbcTemplate, new TransactionTemplate(transactionManager), orchestration);
    }

    @Bean
    @ConditionalOnProperty(name = "app.persistence", havingValue = "memory", matchIfMissing = true)
    public CollectionRunner unavailableCollectionRunner() {
        return new UnavailableCollectionRunner();
    }

    /**
     * 采集后台线程池：核心 1 / 最大 2（同一时刻最多两批入库，避免把数据库打满），
     * 队列 8，超出直接拒绝（由 CollectionJobService 转成 E400 明确提示，不无限堆积）。
     * 线程为 daemon，容器停止时可退出，不阻塞关闭。
     */
    @Bean(name = "collectionJobExecutor", destroyMethod = "shutdown")
    @ConditionalOnProperty(name = "app.persistence", havingValue = "jdbc")
    public java.util.concurrent.ExecutorService collectionJobExecutor(
            @Value("${app.collection.job-pool-size:2}") int poolSize,
            @Value("${app.collection.job-queue-size:8}") int queueSize) {
        final int size = Math.max(1, poolSize);
        java.util.concurrent.ThreadFactory factory = runnable -> {
            Thread thread = new Thread(runnable, "collection-job");
            thread.setDaemon(true);
            return thread;
        };
        return new java.util.concurrent.ThreadPoolExecutor(size, size, 60L, java.util.concurrent.TimeUnit.SECONDS,
                new java.util.concurrent.ArrayBlockingQueue<Runnable>(Math.max(1, queueSize)),
                factory, new java.util.concurrent.ThreadPoolExecutor.AbortPolicy());
    }

    @Bean
    @ConditionalOnProperty(name = "app.persistence", havingValue = "jdbc")
    public CollectionJobService collectionJobService(CollectionRunner runner,
                                                     CollectionTaskRepository taskRepository,
                                                     com.njivt.talent.prediction.service.AsyncTaskService asyncTasks,
                                                     com.njivt.talent.ai.tag.service.SkillTagAggregationService tagAggregation,
                                                     com.njivt.talent.curriculum.service.KnowledgePointMappingService mappingService,
                                                     @org.springframework.beans.factory.annotation.Qualifier("collectionJobExecutor")
                                                     java.util.concurrent.ExecutorService executor) {
        return new CollectionJobService(runner, taskRepository, asyncTasks, tagAggregation, mappingService, executor);
    }
}
