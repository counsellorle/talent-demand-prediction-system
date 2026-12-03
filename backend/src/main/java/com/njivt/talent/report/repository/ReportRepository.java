package com.njivt.talent.report.repository;

import com.njivt.talent.report.domain.Report;

import java.util.List;

/** 报告仓储（内存实现与未来 JDBC 实现共用）。 */
public interface ReportRepository {
    Report save(Report report);
    Report findById(Long id);
    List<Report> findAll();
    List<Report> findByPeriod(String period);
}
