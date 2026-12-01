package com.njivt.talent.curriculum.repository;

import com.njivt.talent.curriculum.domain.KnowledgePoint;
import java.util.ArrayList;
import java.util.List;

public class InMemoryKnowledgePointRepository implements KnowledgePointRepository {
    private final List<KnowledgePoint> items = new ArrayList<>();

    @Override public List<KnowledgePoint> findAll() { return new ArrayList<>(items); }
    @Override public void save(KnowledgePoint point) { items.add(point); }
}
