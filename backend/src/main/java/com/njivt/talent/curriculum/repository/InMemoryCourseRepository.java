package com.njivt.talent.curriculum.repository;

import com.njivt.talent.curriculum.domain.Course;
import java.util.ArrayList;
import java.util.List;

public class InMemoryCourseRepository implements CourseRepository {
    private final List<Course> items = new ArrayList<>();

    @Override public List<Course> findAll() { return new ArrayList<>(items); }
    @Override public void save(Course course) { items.add(course); }
}
