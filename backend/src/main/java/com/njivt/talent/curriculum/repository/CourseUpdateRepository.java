package com.njivt.talent.curriculum.repository;

import com.njivt.talent.curriculum.domain.CourseUpdate;
import java.util.List;

public interface CourseUpdateRepository {
    CourseUpdate save(CourseUpdate update);
    CourseUpdate findById(Long id);
    List<CourseUpdate> findAll();
}
