package com.njivt.talent.curriculum.repository;

import com.njivt.talent.curriculum.domain.Adjustment;
import java.util.List;

public interface AdjustmentRepository {
    Adjustment save(Adjustment adjustment);
    Adjustment findById(Long id);
    List<Adjustment> findByYear(int year);
}
