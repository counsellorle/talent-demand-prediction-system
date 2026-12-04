package com.njivt.talent.curriculum.repository;

import com.njivt.talent.common.persistence.JdbcSupport;
import com.njivt.talent.curriculum.domain.KnowledgePoint;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.util.List;

/**
 * 知识点 JDBC 仓储（M7 / AC-18）。
 * mapping_status 显式为 MAPPED/UNMAPPED，未映射不以空 tag_id 冒充已关联。
 */
public class JdbcKnowledgePointRepository extends JdbcSupport implements KnowledgePointRepository {

    private final RowMapper<KnowledgePoint> mapper = (rs, rowNum) -> {
        KnowledgePoint point = new KnowledgePoint();
        point.setId(rs.getLong("id"));
        point.setPointName(rs.getString("point_name"));
        point.setCourseId(rs.getLong("course_id"));
        point.setTagId(rs.getObject("tag_id") == null ? null : rs.getLong("tag_id"));
        point.setMappingStatus(rs.getString("mapping_status"));
        point.setMappingNote(rs.getString("mapping_note"));
        return point;
    };

    public JdbcKnowledgePointRepository(JdbcTemplate jdbc) {
        super(jdbc);
    }

    @Override
    public List<KnowledgePoint> findAll() {
        return jdbc.query("SELECT * FROM knowledge_point ORDER BY id", mapper);
    }

    @Override
    public void save(KnowledgePoint point) {
        String mappingStatus = point.getMappingStatus() == null
                ? (point.getTagId() == null ? "UNMAPPED" : "MAPPED") : point.getMappingStatus();
        if (point.getId() == null) {
            long id = insert("INSERT INTO knowledge_point(point_name, course_id, tag_id, mapping_status, mapping_note)"
                            + " VALUES(?,?,?,?,?)",
                    point.getPointName(), point.getCourseId(), point.getTagId(), mappingStatus,
                    point.getMappingNote());
            point.setId(id);
            point.setMappingStatus(mappingStatus);
            return;
        }
        update("UPDATE knowledge_point SET point_name = ?, course_id = ?, tag_id = ?, mapping_status = ?,"
                        + " mapping_note = ? WHERE id = ?",
                point.getPointName(), point.getCourseId(), point.getTagId(), mappingStatus,
                point.getMappingNote(), point.getId());
    }
}
