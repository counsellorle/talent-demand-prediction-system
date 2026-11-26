package com.njivt.talent.common;

import com.njivt.talent.ai.vector.CosineVectorStore;
import com.njivt.talent.ai.vector.VectorStore;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** ADR-05 向量检索核心算法测试（不依赖数据库）。 */
class CosineVectorStoreTest {

    @Test
    void cosineIdenticalVectors() {
        float[] a = {1, 0, 0};
        assertEquals(1.0, CosineVectorStore.cosine(a, a), 1e-6);
    }

    @Test
    void cosineOrthogonalVectors() {
        assertEquals(0.0, CosineVectorStore.cosine(new float[]{1, 0}, new float[]{0, 1}), 1e-6);
    }

    @Test
    void cosineRejectsDimensionMismatch() {
        assertThrows(IllegalArgumentException.class,
                () -> CosineVectorStore.cosine(new float[]{1, 0}, new float[]{1}));
    }

    @Test
    void cosineRejectsZeroVector() {
        assertThrows(IllegalArgumentException.class,
                () -> CosineVectorStore.cosine(new float[]{0, 0}, new float[]{1, 0}));
    }

    @Test
    void topKOrderedBySimilarity() {
        List<VectorStore.VectorRecord> records = Arrays.asList(
                new VectorStore.VectorRecord(1L, new float[]{1, 0}),
                new VectorStore.VectorRecord(2L, new float[]{0.9f, 0.1f}),
                new VectorStore.VectorRecord(3L, new float[]{0, 1}));
        List<VectorStore.SimilarityHit> hits =
                CosineVectorStore.similaritySearch(records, new float[]{1, 0}, 2);
        assertEquals(2, hits.size());
        assertEquals(1L, hits.get(0).getTagId());
        assertEquals(2L, hits.get(1).getTagId());
        assertTrue(hits.get(0).getScore() >= hits.get(1).getScore());
    }

    @Test
    void blobRoundTrip() {
        float[] v = {0.1f, 0.2f, 0.3f};
        assertArrayEquals(v, CosineVectorStore.fromBytes(CosineVectorStore.toBytes(v)), 1e-6f);
    }
}
