package com.njivt.talent.ai.tag.repository;

import com.njivt.talent.ai.tag.domain.SkillTag;
import com.njivt.talent.ai.tag.domain.TagStatus;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 内存标签仓储（默认，无 MySQL 环境）。按 id 存储，保留插入顺序。
 */
@Component
public class InMemorySkillTagRepository implements SkillTagRepository {

    private final ConcurrentHashMap<Long, SkillTag> store = new ConcurrentHashMap<>();
    private final AtomicLong seq = new AtomicLong(0);

    @Override
    public SkillTag save(SkillTag tag) {
        Long id = tag.getId() == null ? seq.incrementAndGet() : tag.getId();
        SkillTag stored = tag.withId(id);
        store.put(id, stored);
        return stored;
    }

    @Override
    public Optional<SkillTag> findById(Long id) {
        return Optional.ofNullable(store.get(id));
    }

    @Override
    public List<SkillTag> findAll() {
        return new ArrayList<>(store.values());
    }

    @Override
    public List<SkillTag> findByStatus(TagStatus status) {
        List<SkillTag> out = new ArrayList<>();
        for (SkillTag t : store.values()) {
            if (t.getStatus() == status) out.add(t);
        }
        return out;
    }
}
