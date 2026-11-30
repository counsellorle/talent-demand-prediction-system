package com.njivt.talent.collection.repository;

import com.njivt.talent.collection.domain.CollectionTask;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 内存仓储（T-013）：仅用于 M1 无 MySQL 环境下的逻辑验证。
 * 注意：进程重启不持久化；真实持久化由后续 MyBatis 实现替换（db-design.md V3 collection_task 表已建）。
 */
public class InMemoryCollectionTaskRepository implements CollectionTaskRepository {
    private final ConcurrentHashMap<Long, CollectionTask> store = new ConcurrentHashMap<>();
    private final AtomicLong seq = new AtomicLong(0);

    @Override
    public CollectionTask save(CollectionTask task) {
        if (task.getId() == null) {
            task.setId(seq.incrementAndGet());
        }
        store.put(task.getId(), task);
        return task;
    }

    @Override
    public Optional<CollectionTask> findById(Long id) {
        return Optional.ofNullable(store.get(id));
    }

    @Override
    public List<CollectionTask> findAll() {
        return new ArrayList<>(store.values());
    }
}
