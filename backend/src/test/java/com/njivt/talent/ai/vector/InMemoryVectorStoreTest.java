package com.njivt.talent.ai.vector;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * T-026 / AC-11 验证：向量存储实例方法可用、按 model_version 隔离、Top-K 可追溯。
 * 内存实现作为无 MySQL 环境的默认仓储；真实 MySQL 用 JdbcVectorStore（同接口）。
 */
class InMemoryVectorStoreTest {

    private VectorStore store;

    @BeforeEach
    void setup() {
        store = new InMemoryVectorStore();
    }

    @Test
    void ac11_upsertLoadSearch_isTraceable() {
        store.upsert(1L, "v1", new float[]{1, 0});
        store.upsert(2L, "v1", new float[]{0.9f, 0.1f});
        store.upsert(3L, "v1", new float[]{0, 1});

        assertEquals(3, store.loadAll("v1").size());

        List<VectorStore.SimilarityHit> hits = store.search("v1", new float[]{1, 0}, 2);
        assertEquals(2, hits.size());
        assertEquals(1L, hits.get(0).getTagId(), "Top1 应是最相似的标签1");
        assertTrue(hits.get(0).getScore() >= hits.get(1).getScore());
    }

    @Test
    void differentModelVersions_isolated() {
        store.upsert(1L, "v1", new float[]{1, 0});
        store.upsert(1L, "v2", new float[]{0, 1});
        assertEquals(1, store.loadAll("v1").size());
        assertEquals(1, store.loadAll("v2").size());
        assertArrayEquals(new float[]{1, 0}, store.loadAll("v1").get(0).getEmbedding());
        assertArrayEquals(new float[]{0, 1}, store.loadAll("v2").get(0).getEmbedding());
    }

    @Test
    void deleteByModelVersion_onlyRemovesThatVersion() {
        store.upsert(1L, "v1", new float[]{1, 0});
        store.upsert(2L, "v2", new float[]{0, 1});
        store.deleteByModelVersion("v1");
        assertTrue(store.loadAll("v1").isEmpty());
        assertEquals(1, store.loadAll("v2").size());
    }

    @Test
    void upsertSameTagVersion_overwrites() {
        store.upsert(1L, "v1", new float[]{1, 0});
        store.upsert(1L, "v1", new float[]{0, 1});
        assertEquals(1, store.loadAll("v1").size());
        assertArrayEquals(new float[]{0, 1}, store.loadAll("v1").get(0).getEmbedding());
    }

    @Test
    void dimensionMismatch_throwsExplicit() {
        store.upsert(1L, "v1", new float[]{1, 0});
        assertThrows(IllegalArgumentException.class,
                () -> store.search("v1", new float[]{1, 0, 0}, 1));
    }
}
