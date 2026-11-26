package com.njivt.talent.ai.vector;

import java.util.List;

/**
 * 向量存储与检索抽象（ADR-05：MySQL BLOB 存向量 + Java 相似度计算）。
 * embedding 由 LlmGateway 生成（D-03 纯网关），本接口只负责存储与检索。
 */
public interface VectorStore {

    /** 保存/更新某标签在指定模型版本下的向量。 */
    void upsert(Long tagId, String modelVersion, float[] embedding);

    /** 按模型版本加载全部向量（十万级可全量；更大规模须分页，见 ADR-05）。 */
    List<VectorRecord> loadAll(String modelVersion);

    /** 相似度检索：返回与查询向量最相似的 Top-K 标签 ID 及得分。 */
    List<SimilarityHit> search(String modelVersion, float[] query, int topK);

    /** 删除指定模型版本的全部向量（切换 embedding 模型时重建）。 */
    void deleteByModelVersion(String modelVersion);

    class VectorRecord {
        private final Long tagId;
        private final float[] embedding;
        public VectorRecord(Long tagId, float[] embedding) {
            this.tagId = tagId; this.embedding = embedding;
        }
        public Long getTagId() { return tagId; }
        public float[] getEmbedding() { return embedding; }
    }

    class SimilarityHit {
        private final Long tagId;
        private final double score;
        public SimilarityHit(Long tagId, double score) { this.tagId = tagId; this.score = score; }
        public Long getTagId() { return tagId; }
        public double getScore() { return score; }
    }
}
