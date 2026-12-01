package com.njivt.talent.curriculum.repository;

import com.njivt.talent.curriculum.domain.Adjustment;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

public class InMemoryAdjustmentRepository implements AdjustmentRepository {
    private final Map<Long, Adjustment> store = new LinkedHashMap<>();
    private final AtomicLong seq = new AtomicLong(1);

    @Override
    public Adjustment save(Adjustment adjustment) {
        if (adjustment.getId() == null) {
            adjustment.setId(seq.getAndIncrement());
        }
        store.put(adjustment.getId(), adjustment);
        return adjustment;
    }

    @Override
    public Adjustment findById(Long id) {
        return store.get(id);
    }

    @Override
    public List<Adjustment> findByYear(int year) {
        return store.values().stream()
                .filter(a -> a.getYear() == year)
                .collect(Collectors.toList());
    }
}
