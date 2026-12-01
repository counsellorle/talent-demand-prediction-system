package com.njivt.talent.curriculum.repository;

import com.njivt.talent.curriculum.domain.ProjectCase;
import java.util.List;

public interface ProjectCaseRepository {
    List<ProjectCase> findAll();
    void save(ProjectCase projectCase);
}
