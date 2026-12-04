package com.njivt.talent.ai.tag.service;

import org.springframework.jdbc.core.JdbcTemplate;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 技能证据 JDBC 实现：按 skill_requirement 聚合采集到的技能出现次数。
 * 只读查询，不做任何推测性补全。
 */
public class JdbcSkillEvidenceRepository implements SkillEvidenceRepository {

    private final JdbcTemplate jdbc;

    public JdbcSkillEvidenceRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Map<String, Integer> countsByName() {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT skill_requirement AS name, COUNT(*) AS c FROM skill"
                        + " WHERE skill_requirement IS NOT NULL AND skill_requirement <> ''"
                        + " GROUP BY skill_requirement");
        Map<String, Integer> counts = new LinkedHashMap<String, Integer>();
        for (Map<String, Object> row : rows) {
            String name = (String) row.get("name");
            Number c = (Number) row.get("c");
            if (name != null && c != null) {
                counts.put(name, c.intValue());
            }
        }
        return counts;
    }
}
