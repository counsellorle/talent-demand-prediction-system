package com.njivt.talent.report.repository;

import com.njivt.talent.common.persistence.JdbcSupport;
import com.njivt.talent.report.domain.Report;
import com.njivt.talent.report.domain.ReportStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 报告 JDBC 仓储（M7 / REQ-16 / AC-22）。
 * formats 为 NOT NULL 列（INV-12 必须三格式），领域无该字段，落库时固定写 WORD/EXCEL/PDF；
 * file_urls 以 JSON 保存格式到相对路径的映射，下载时由 ReportDownloadService 解析。
 */
public class JdbcReportRepository extends JdbcSupport implements ReportRepository {

    /** INV-12：报告必须同时提供三种格式。 */
    private static final List<String> FORMATS = Arrays.asList("WORD", "EXCEL", "PDF");

    private final RowMapper<Report> mapper = (rs, rowNum) -> {
        Report report = new Report();
        report.setId(rs.getLong("id"));
        report.setReportName(rs.getString("report_name"));
        report.setReportType(rs.getString("report_type"));
        report.setPeriod(rs.getString("period"));
        report.setFileUrls(parseStringMap(rs.getString("file_urls")));
        report.setSourceRef(rs.getString("source_ref"));
        report.setStatus(ReportStatus.valueOf(rs.getString("status")));
        report.setGeneratedBy(rs.getObject("generated_by") == null ? null : rs.getLong("generated_by"));
        report.setGeneratedAt(localDateTime(rs.getTimestamp("generated_at")));
        report.setFailMessage(rs.getString("fail_message"));
        return report;
    };

    public JdbcReportRepository(JdbcTemplate jdbc) {
        super(jdbc);
    }

    @Override
    public Report save(Report report) {
        String fileUrls = json(report.getFileUrls());
        if (report.getId() == null || findById(report.getId()) == null) {
            long id = insert("INSERT INTO report(report_name, report_type, period, formats, file_urls,"
                            + " source_ref, status, generated_by, generated_at, fail_message)"
                            + " VALUES(?,?,?,?,?,?,?,?,?,?)",
                    report.getReportName(), report.getReportType(), report.getPeriod(),
                    json(FORMATS), fileUrls, report.getSourceRef(),
                    report.getStatus() == null ? ReportStatus.GENERATING.name() : report.getStatus().name(),
                    report.getGeneratedBy(), ts(report.getGeneratedAt()), report.getFailMessage());
            report.setId(id);
            return report;
        }
        update("UPDATE report SET report_name = ?, report_type = ?, period = ?, file_urls = ?,"
                        + " source_ref = ?, status = ?, generated_by = ?, generated_at = ?, fail_message = ?"
                        + " WHERE id = ?",
                report.getReportName(), report.getReportType(), report.getPeriod(), fileUrls,
                report.getSourceRef(), report.getStatus().name(), report.getGeneratedBy(),
                ts(report.getGeneratedAt()), report.getFailMessage(), report.getId());
        return report;
    }

    @Override
    public Report findById(Long id) {
        if (id == null) {
            return null;
        }
        List<Report> list = jdbc.query("SELECT * FROM report WHERE id = ?", mapper, id);
        return list.isEmpty() ? null : list.get(0);
    }

    @Override
    public List<Report> findAll() {
        return jdbc.query("SELECT * FROM report ORDER BY id DESC", mapper);
    }

    @Override
    public List<Report> findByPeriod(String period) {
        return jdbc.query("SELECT * FROM report WHERE period = ? ORDER BY id DESC", mapper, period);
    }
}
