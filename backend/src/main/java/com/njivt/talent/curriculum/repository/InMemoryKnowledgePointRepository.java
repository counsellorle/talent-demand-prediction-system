package com.njivt.talent.curriculum.repository;

import com.njivt.talent.curriculum.domain.KnowledgePoint;

import java.util.ArrayList;
import java.util.List;

/**
 * 内存知识点仓储。save 按 id 更新（id 已存在则替换），避免映射回填时产生重复行。
 */
public class InMemoryKnowledgePointRepository implements KnowledgePointRepository {
    private final List<KnowledgePoint> items = new ArrayList<>();

    @Override
    public synchronized List<KnowledgePoint> findAll() {
        return new ArrayList<>(items);
    }

    @Override
    public synchronized void save(KnowledgePoint point) {
        if (point.getId() != null) {
            for (int i = 0; i < items.size(); i++) {
                if (point.getId().equals(items.get(i).getId())) {
                    items.set(i, point);
                    return;
                }
            }
        }
        items.add(point);
    }
}
