package com.njivt.talent.curriculum.repository;

import com.njivt.talent.curriculum.domain.ProjectCase;
import java.util.ArrayList;
import java.util.List;

public class InMemoryProjectCaseRepository implements ProjectCaseRepository {
    private final List<ProjectCase> items = new ArrayList<>();

    @Override public List<ProjectCase> findAll() { return new ArrayList<>(items); }
    @Override public void save(ProjectCase projectCase) { items.add(projectCase); }
}
