package com.njivt.talent.ai.tag.repository;

import com.njivt.talent.ai.tag.domain.SkillTag;
import com.njivt.talent.ai.tag.domain.TagStatus;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 内存标签仓储（app.persistence=memory，无 MySQL 环境）。
 * 注意：不再用 @Component 自动注册，改由 TagConfig 按 app.persistence 条件装配，
 * 否则 JDBC 模式下会同时存在两个 SkillTagRepository 导致启动冲突。
 */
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
