package com.njivt.talent.curriculum.repository;

import com.njivt.talent.common.persistence.JdbcSupport;
import com.njivt.talent.curriculum.domain.AnnualReport;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.util.List;

/**
 * 年度调整报告归档 JDBC 仓储（M7 / AC-22）。
 * source_refs 以 JSON 数组保存，归档后来源链路可追溯（INV-11）。
 */
public class JdbcAnnualReportRepository extends JdbcSupport implements ReportRepository {

    private final RowMapper<AnnualReport> mapper = (rs, rowNum) -> {
        AnnualReport report = new AnnualReport();
        report.setId(rs.getLong("id"));
        report.setYear(rs.getInt("year"));
        report.setAdviceCount(rs.getInt("advice_count"));
        report.setQualified(rs.getBoolean("qualified"));
        report.setGapMessage(rs.getString("gap_message"));
        report.setSourceRefs(parseList(rs.getString("source_refs"), String.class));
        report.setArchivedAt(localDateTime(rs.getTimestamp("archived_at")));
        return report;
    };

    public JdbcAnnualReportRepository(JdbcTemplate jdbc) {
        super(jdbc);
    }

    @Override
    public AnnualReport save(AnnualReport report) {
        if (report.getId() == null) {
            long id = insert("INSERT INTO annual_report(year, advice_count, qualified, gap_message,"
                            + " source_refs, archived_at) VALUES(?,?,?,?,?,?)",
                    report.getYear(), report.getAdviceCount(), report.isQualified() ? 1 : 0,
                    report.getGapMessage(), json(readRefs(report)), ts(report.getArchivedAt()));
            report.setId(id);
            return report;
        }
        update("UPDATE annual_report SET year = ?, advice_count = ?, qualified = ?, gap_message = ?,"
                        + " source_refs = ?, archived_at = ? WHERE id = ?",
                report.getYear(), report.getAdviceCount(), report.isQualified() ? 1 : 0,
                report.getGapMessage(), json(readRefs(report)), ts(report.getArchivedAt()), report.getId());
        return report;
    }

    @Override
    public AnnualReport findById(Long id) {
        if (id == null) {
            return null;
        }
        List<AnnualReport> list = jdbc.query("SELECT * FROM annual_report WHERE id = ?", mapper, id);
        return list.isEmpty() ? null : list.get(0);
    }

    private List<String> readRefs(AnnualReport report) {
        return report.getSourceRefs() == null ? new java.util.ArrayList<String>() : report.getSourceRefs();
    }
}
