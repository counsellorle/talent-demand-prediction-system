package com.njivt.talent.curriculum.repository;

import com.njivt.talent.curriculum.domain.KnowledgePoint;
import java.util.List;

public interface KnowledgePointRepository {
    List<KnowledgePoint> findAll();
    void save(KnowledgePoint point);
}
