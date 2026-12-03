package com.njivt.talent.report.repository;

import com.njivt.talent.report.domain.Report;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** 报告内存仓储（与 M3/M4 一致，无 DB 亦可验证业务逻辑）。 */
public class InMemoryReportRepository implements ReportRepository {
    private final Map<Long, Report> store = new LinkedHashMap<>();
    private long seq = 0;

    @Override
    public synchronized Report save(Report report) {
        if (report.getId() == null) {
            report.setId(++seq);
        }
        store.put(report.getId(), report);
        return report;
    }

    @Override
    public Report findById(Long id) {
        return id == null ? null : store.get(id);
    }

    @Override
    public List<Report> findAll() {
        return new ArrayList<>(store.values());
    }

    @Override
    public List<Report> findByPeriod(String period) {
        List<Report> result = new ArrayList<>();
        for (Report r : store.values()) {
            if (period != null && period.equals(r.getPeriod())) result.add(r);
        }
        return result;
    }
}
