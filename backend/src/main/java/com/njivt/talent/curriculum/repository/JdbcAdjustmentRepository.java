package com.njivt.talent.curriculum.repository;

import com.njivt.talent.common.persistence.JdbcSupport;
import com.njivt.talent.curriculum.domain.Adjustment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.util.List;

/**
 * 专业调整建议 JDBC 仓储（M7 / INV-04 / AC-20/21）。
 * project_list 与 source_refs 以 JSON 数组保存；source_refs 承载来源链路（INV-11）。
 */
public class JdbcAdjustmentRepository extends JdbcSupport implements AdjustmentRepository {

    private final RowMapper<Adjustment> mapper = (rs, rowNum) -> {
        Adjustment adjustment = new Adjustment();
        adjustment.setId(rs.getLong("id"));
        adjustment.setYear(rs.getInt("year"));
        adjustment.setChangeType(rs.getString("change_type"));
        adjustment.setPriority(rs.getString("priority"));
        adjustment.setTargetMajor(rs.getString("target_major"));
        adjustment.setSuggestion(rs.getString("suggestion"));
        adjustment.setBasis(rs.getString("basis"));
        adjustment.setProjectList(parseList(rs.getString("project_list"), String.class));
        adjustment.setSourceRefs(parseList(rs.getString("source_refs"), String.class));
        adjustment.setStatus(rs.getString("status"));
        adjustment.setConfirmedBy(rs.getString("confirmed_by"));
        adjustment.setConfirmerId(rs.getObject("confirmer_id") == null ? null : rs.getLong("confirmer_id"));
        adjustment.setConfirmedAt(localDateTime(rs.getTimestamp("confirmed_at")));
        adjustment.setCreatedAt(localDateTime(rs.getTimestamp("created_at")));
        return adjustment;
    };

    public JdbcAdjustmentRepository(JdbcTemplate jdbc) {
        super(jdbc);
    }

    @Override
    public Adjustment save(Adjustment adjustment) {
        String projects = json(adjustment.getProjectList() == null
                ? new java.util.ArrayList<String>() : adjustment.getProjectList());
        String refs = json(adjustment.getSourceRefs());
        if (adjustment.getId() == null) {
            long id = insert("INSERT INTO adjustment(year, change_type, priority, target_major, suggestion, basis,"
                            + " project_list, source_refs, status, confirmed_by, confirmer_id, confirmed_at)"
                            + " VALUES(?,?,?,?,?,?,?,?,?,?,?,?)",
                    adjustment.getYear(), adjustment.getChangeType(), adjustment.getPriority(),
                    adjustment.getTargetMajor(), adjustment.getSuggestion(), adjustment.getBasis(),
                    projects, refs,
                    adjustment.getStatus() == null ? "DRAFT" : adjustment.getStatus(),
                    adjustment.getConfirmedBy(),
                    adjustment.getConfirmerId(), ts(adjustment.getConfirmedAt()));
            adjustment.setId(id);
            return adjustment;
        }
        update("UPDATE adjustment SET year = ?, change_type = ?, priority = ?, target_major = ?, suggestion = ?,"
                        + " basis = ?, project_list = ?, source_refs = ?, status = ?, confirmed_by = ?,"
                        + " confirmer_id = ?, confirmed_at = ? WHERE id = ?",
                adjustment.getYear(), adjustment.getChangeType(), adjustment.getPriority(),
                adjustment.getTargetMajor(), adjustment.getSuggestion(), adjustment.getBasis(),
                projects, refs,
                adjustment.getStatus(), adjustment.getConfirmedBy(), adjustment.getConfirmerId(),
                ts(adjustment.getConfirmedAt()), adjustment.getId());
        return adjustment;
    }

    @Override
    public Adjustment findById(Long id) {
        if (id == null) {
            return null;
        }
        List<Adjustment> list = jdbc.query("SELECT * FROM adjustment WHERE id = ?", mapper, id);
        return list.isEmpty() ? null : list.get(0);
    }

    @Override
    public List<Adjustment> findByYear(int year) {
        return jdbc.query("SELECT * FROM adjustment WHERE year = ? ORDER BY id DESC", mapper, year);
    }
}
