package com.njivt.talent.curriculum.repository;

import com.njivt.talent.common.persistence.JdbcSupport;
import com.njivt.talent.curriculum.domain.ProjectCase;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.util.List;

/**
 * 项目案例 JDBC 仓储（M7 / REQ-13）。phase 为软件工程环节（需求/设计/编码/测试/部署/运维）。
 */
public class JdbcProjectCaseRepository extends JdbcSupport implements ProjectCaseRepository {

    private final RowMapper<ProjectCase> mapper = (rs, rowNum) -> {
        ProjectCase projectCase = new ProjectCase();
        projectCase.setId(rs.getLong("id"));
        projectCase.setCaseName(rs.getString("case_name"));
        projectCase.setPhase(rs.getString("phase"));
        projectCase.setDescription(rs.getString("description"));
        projectCase.setResourceUrl(rs.getString("resource_url"));
        return projectCase;
    };

    public JdbcProjectCaseRepository(JdbcTemplate jdbc) {
        super(jdbc);
    }

    @Override
    public List<ProjectCase> findAll() {
        return jdbc.query("SELECT * FROM project_case ORDER BY id", mapper);
    }

    @Override
    public void save(ProjectCase projectCase) {
        if (projectCase.getId() == null) {
            long id = insert("INSERT INTO project_case(case_name, phase, description, resource_url)"
                            + " VALUES(?,?,?,?)",
                    projectCase.getCaseName(), projectCase.getPhase(),
                    projectCase.getDescription(), projectCase.getResourceUrl());
            projectCase.setId(id);
            return;
        }
        update("UPDATE project_case SET case_name = ?, phase = ?, description = ?, resource_url = ? WHERE id = ?",
                projectCase.getCaseName(), projectCase.getPhase(), projectCase.getDescription(),
                projectCase.getResourceUrl(), projectCase.getId());
    }
}
