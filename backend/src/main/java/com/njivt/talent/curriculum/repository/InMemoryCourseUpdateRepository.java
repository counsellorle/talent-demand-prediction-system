package com.njivt.talent.curriculum.repository;

import com.njivt.talent.curriculum.domain.CourseUpdate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

public class InMemoryCourseUpdateRepository implements CourseUpdateRepository {
    private final Map<Long, CourseUpdate> store = new LinkedHashMap<>();
    private final AtomicLong seq = new AtomicLong(1);

    @Override
    public CourseUpdate save(CourseUpdate update) {
        if (update.getId() == null) {
            update.setId(seq.getAndIncrement());
        }
        store.put(update.getId(), update);
        return update;
    }

    @Override
    public CourseUpdate findById(Long id) {
        return store.get(id);
    }

    @Override
    public List<CourseUpdate> findAll() {
        return new ArrayList<>(store.values());
    }
}
