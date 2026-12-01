package com.njivt.talent.ai.vector;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 内存向量仓储（T-026）：无 MySQL 环境下的默认实现，供语义检索与测试使用。
 * 按 model_version 隔离，切换模型版本互不影响；真实 MySQL 用 JdbcVectorStore。
 */
@Component
@ConditionalOnProperty(name = "app.vector.store", havingValue = "memory", matchIfMissing = true)
public class InMemoryVectorStore implements VectorStore {

    /** model_version -> (tag_id -> embedding) */
    private final Map<String, Map<Long, float[]>> store = new ConcurrentHashMap<>();

    @Override
    public void upsert(Long tagId, String modelVersion, float[] embedding) {
        if (embedding == null || embedding.length == 0) {
            throw new IllegalArgumentException("向量不能为空");
        }
        store.computeIfAbsent(modelVersion, k -> new ConcurrentHashMap<>())
                .put(tagId, embedding.clone());
    }

    @Override
    public List<VectorRecord> loadAll(String modelVersion) {
        Map<Long, float[]> m = store.get(modelVersion);
        if (m == null) return new ArrayList<>();
        List<VectorRecord> out = new ArrayList<>();
        for (Map.Entry<Long, float[]> e : m.entrySet()) {
            out.add(new VectorRecord(e.getKey(), e.getValue().clone()));
        }
        return out;
    }

    @Override
    public List<SimilarityHit> search(String modelVersion, float[] query, int topK) {
        return CosineVectorStore.similaritySearch(loadAll(modelVersion), query, topK);
    }

    @Override
    public void deleteByModelVersion(String modelVersion) {
        store.remove(modelVersion);
    }
}
