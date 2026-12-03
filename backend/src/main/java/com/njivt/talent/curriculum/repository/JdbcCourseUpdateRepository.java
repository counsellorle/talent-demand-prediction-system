package com.njivt.talent.curriculum.repository;

import com.njivt.talent.common.persistence.JdbcSupport;
import com.njivt.talent.curriculum.domain.CourseUpdate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.util.List;

/**
 * 课程更新建议 JDBC 仓储（M7 / INV-10）。
 * 未审批不生效：status 由服务层流转（PENDING → APPROVED/REJECTED），仓储只负责持久化。
 */
public class JdbcCourseUpdateRepository extends JdbcSupport implements CourseUpdateRepository {

    private final RowMapper<CourseUpdate> mapper = (rs, rowNum) -> {
        CourseUpdate update = new CourseUpdate();
        update.setId(rs.getLong("id"));
        update.setCourseId(rs.getLong("course_id"));
        update.setProposerId(rs.getLong("proposer_id"));
        update.setProposal(rs.getString("proposal"));
        update.setStatus(rs.getString("status"));
        update.setApproverId(rs.getObject("approver_id") == null ? null : rs.getLong("approver_id"));
        update.setApprovedAt(localDateTime(rs.getTimestamp("approved_at")));
        update.setCreatedAt(localDateTime(rs.getTimestamp("created_at")));
        return update;
    };

    public JdbcCourseUpdateRepository(JdbcTemplate jdbc) {
        super(jdbc);
    }

    @Override
    public CourseUpdate save(CourseUpdate update) {
        if (update.getId() == null) {
            long id = insert("INSERT INTO course_update(course_id, proposer_id, proposal, status, approver_id, approved_at)"
                            + " VALUES(?,?,?,?,?,?)",
                    update.getCourseId(), update.getProposerId(), update.getProposal(),
                    update.getStatus() == null ? "PENDING" : update.getStatus(),
                    update.getApproverId(), ts(update.getApprovedAt()));
            update.setId(id);
            return update;
        }
        update("UPDATE course_update SET course_id = ?, proposer_id = ?, proposal = ?, status = ?,"
                        + " approver_id = ?, approved_at = ? WHERE id = ?",
                update.getCourseId(), update.getProposerId(), update.getProposal(), update.getStatus(),
                update.getApproverId(), ts(update.getApprovedAt()), update.getId());
        return update;
    }

    @Override
    public CourseUpdate findById(Long id) {
        if (id == null) {
            return null;
        }
        List<CourseUpdate> list = jdbc.query("SELECT * FROM course_update WHERE id = ?", mapper, id);
        return list.isEmpty() ? null : list.get(0);
    }

    @Override
    public List<CourseUpdate> findAll() {
        return jdbc.query("SELECT * FROM course_update ORDER BY id DESC", mapper);
    }
}
