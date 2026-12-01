package com.njivt.talent.ai.vector;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * T-026 真实 MySQL 集成测试：JdbcVectorStore 读写 skill_embedding 表（BLOB + model_version）。
 * 仅在 DB_URL/DB_USER/DB_PASSWORD 设置时运行；用随机 model_version 隔离测试数据。
 */
class JdbcVectorStoreRealDbTest {

    private JdbcVectorStore store;
    private JdbcTemplate jdbc;
    private String modelVersion;

    @BeforeEach
    void setup() {
        String url = System.getenv("DB_URL");
        String user = System.getenv("DB_USER");
        String password = System.getenv("DB_PASSWORD");
        Assumptions.assumeTrue(url != null && !url.isEmpty(), "无真实 DB 环境变量，跳过");
        DriverManagerDataSource ds = new DriverManagerDataSource(url, user, password);
        ds.setDriverClassName("com.mysql.cj.jdbc.Driver");
        jdbc = new JdbcTemplate(ds);
        store = new JdbcVectorStore(jdbc);
        modelVersion = "test-" + UUID.randomUUID().toString().substring(0, 8);
    }

    @Test
    void realDb_upsertLoadSearchDelete() {
        try {
            store.upsert(101L, modelVersion, new float[]{1, 0, 0});
            store.upsert(102L, modelVersion, new float[]{0.9f, 0.1f, 0});
            store.upsert(103L, modelVersion, new float[]{0, 1, 0});

            assertEquals(3, store.loadAll(modelVersion).size());
            List<VectorStore.SimilarityHit> hits = store.search(modelVersion, new float[]{1, 0, 0}, 2);
            assertEquals(2, hits.size());
            assertEquals(101L, hits.get(0).getTagId(), "Top1 应是最相似的标签101");
            assertTrue(hits.get(0).getScore() >= hits.get(1).getScore());

            // 幂等：重复 upsert 同一 (tag, version) 不产生重复行
            store.upsert(101L, modelVersion, new float[]{0, 0, 1});
            assertEquals(3, store.loadAll(modelVersion).size());
        } finally {
            store.deleteByModelVersion(modelVersion);
        }
        assertTrue(store.loadAll(modelVersion).isEmpty(), "删除后该版本向量应清空");
    }

    @Test
    void dimensionMismatch_throwsExplicit() {
        store.upsert(201L, modelVersion, new float[]{1, 0});
        try {
            assertThrows(IllegalArgumentException.class,
                    () -> store.search(modelVersion, new float[]{1, 0, 0}, 1));
        } finally {
            store.deleteByModelVersion(modelVersion);
        }
    }
}
