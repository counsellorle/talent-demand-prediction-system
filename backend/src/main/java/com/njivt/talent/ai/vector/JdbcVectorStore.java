package com.njivt.talent.ai.vector;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * MySQL 向量仓储（T-026 / ADR-05）：读写 V2 skill_embedding 表（BLOB + model_version）。
 * 通过 app.vector.store=jdbc 启用；无 MySQL 环境默认用 InMemoryVectorStore。
 * 不建物理外键，tag_id 对应 skill_tag.id，切换 embedding 模型须按版本重建向量。
 */
@Component
@ConditionalOnProperty(name = "app.vector.store", havingValue = "jdbc")
public class JdbcVectorStore implements VectorStore {

    private final JdbcTemplate jdbc;

    public JdbcVectorStore(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Override
    public void upsert(Long tagId, String modelVersion, float[] embedding) {
        if (embedding == null || embedding.length == 0) {
            throw new IllegalArgumentException("向量不能为空");
        }
        byte[] blob = CosineVectorStore.toBytes(embedding);
        // 按 (tag_id, model_version) 唯一；先删后插保证幂等
        jdbc.update("DELETE FROM skill_embedding WHERE tag_id=? AND model_version=?", tagId, modelVersion);
        jdbc.update("INSERT INTO skill_embedding(tag_id, model_version, dim, embedding) VALUES(?,?,?,?)",
                tagId, modelVersion, embedding.length, blob);
    }

    @Override
    public List<VectorRecord> loadAll(String modelVersion) {
        return jdbc.query(
                "SELECT tag_id, embedding FROM skill_embedding WHERE model_version=?",
                (rs, rowNum) -> new VectorStore.VectorRecord(
                        rs.getLong("tag_id"),
                        CosineVectorStore.fromBytes(rs.getBytes("embedding"))),
                modelVersion);
    }

    @Override
    public List<SimilarityHit> search(String modelVersion, float[] query, int topK) {
        return CosineVectorStore.similaritySearch(loadAll(modelVersion), query, topK);
    }

    @Override
    public void deleteByModelVersion(String modelVersion) {
        jdbc.update("DELETE FROM skill_embedding WHERE model_version=?", modelVersion);
    }
}
