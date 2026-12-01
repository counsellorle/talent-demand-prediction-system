package com.njivt.talent.ai.vector;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 余弦相似度算法与 BLOB 序列化工具（ADR-05）。
 * 存储/检索由 VectorStore 实现承担：InMemoryVectorStore（默认）或 JdbcVectorStore（MySQL）。
 */
public class CosineVectorStore {

    private CosineVectorStore() { }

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

    /** 内存 Top-K 检索（由 VectorStore.search 调用）。 */
    public static List<VectorStore.SimilarityHit> similaritySearch(
            List<VectorStore.VectorRecord> records, float[] query, int topK) {
        List<VectorStore.SimilarityHit> hits = new ArrayList<>();
        for (VectorStore.VectorRecord r : records) {
            hits.add(new VectorStore.SimilarityHit(r.getTagId(), cosine(query, r.getEmbedding())));
        }
        hits.sort(Comparator.comparingDouble(VectorStore.SimilarityHit::getScore).reversed());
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
