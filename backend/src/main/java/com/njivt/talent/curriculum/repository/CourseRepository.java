package com.njivt.talent.curriculum.repository;

import com.njivt.talent.curriculum.domain.Course;
import java.util.List;

public interface CourseRepository {
    List<Course> findAll();
    void save(Course course);
}
