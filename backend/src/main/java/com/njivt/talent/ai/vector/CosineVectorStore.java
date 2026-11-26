package com.njivt.talent.ai.vector;

import org.springframework.stereotype.Component;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 基于内存 + MySQL BLOB 的向量检索实现（ADR-05，M0 骨架）。
 * M0：相似度计算与 Top-K 逻辑（可独立测试，不依赖数据库）。
 * M2：接入 skill_embedding 表的读写（JdbcTemplate / MyBatis-Plus）。
 */
@Component
public class CosineVectorStore implements VectorStore {

    @Override
    public void upsert(Long tagId, String modelVersion, float[] embedding) {
        throw new UnsupportedOperationException("M2 实现：写入 MySQL skill_embedding");
    }

    @Override
    public List<VectorRecord> loadAll(String modelVersion) {
        throw new UnsupportedOperationException("M2 实现：按 model_version 从 MySQL 加载向量");
    }

    @Override
    public List<SimilarityHit> search(String modelVersion, float[] query, int topK) {
        throw new UnsupportedOperationException("M2 实现：加载向量后调用 similaritySearch");
    }

    @Override
    public void deleteByModelVersion(String modelVersion) {
        throw new UnsupportedOperationException("M2 实现：按 model_version 删除向量");
    }

    /** 余弦相似度；维度不一致或零向量显式抛错（失败显式原则）。 */
    public static double cosine(float[] a, float[] b) {
        if (a == null || b == null || a.length != b.length) {
            throw new IllegalArgumentException("向量维度不一致或为空");
        }
        double dot = 0, na = 0, nb = 0;
        for (int i = 0; i < a.length; i++) {
            dot += (double) a[i] * b[i];
            na += (double) a[i] * a[i];
            nb += (double) b[i] * b[i];
        }
        if (na == 0 || nb == 0) throw new IllegalArgumentException("零向量无法计算余弦相似度");
        return dot / (Math.sqrt(na) * Math.sqrt(nb));
    }

    /** 内存 Top-K 检索（M2 由 search 调用）。 */
    public static List<SimilarityHit> similaritySearch(List<VectorRecord> records, float[] query, int topK) {
        List<SimilarityHit> hits = new ArrayList<>();
        for (VectorRecord r : records) {
            hits.add(new SimilarityHit(r.getTagId(), cosine(query, r.getEmbedding())));
        }
        hits.sort(Comparator.comparingDouble(SimilarityHit::getScore).reversed());
        return hits.size() <= topK ? hits : new ArrayList<>(hits.subList(0, topK));
    }

    /** 向量 <-> BLOB 序列化（M2 存取 MySQL 时使用，小端字节序）。 */
    public static byte[] toBytes(float[] v) {
        ByteBuffer buf = ByteBuffer.allocate(v.length * Float.BYTES);
        for (float f : v) buf.putFloat(f);
        return buf.array();
    }

    public static float[] fromBytes(byte[] bytes) {
        if (bytes == null || bytes.length % Float.BYTES != 0) {
            throw new IllegalArgumentException("向量 BLOB 长度非法");
        }
        int n = bytes.length / Float.BYTES;
        float[] v = new float[n];
        ByteBuffer buf = ByteBuffer.wrap(bytes);
        for (int i = 0; i < n; i++) v[i] = buf.getFloat();
        return v;
    }
}
