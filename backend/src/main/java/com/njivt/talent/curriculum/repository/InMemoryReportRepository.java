package com.njivt.talent.curriculum.repository;

import com.njivt.talent.curriculum.domain.AnnualReport;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

public class InMemoryReportRepository implements ReportRepository {
    private final Map<Long, AnnualReport> store = new LinkedHashMap<>();
    private final AtomicLong seq = new AtomicLong(1);

    @Override
    public AnnualReport save(AnnualReport report) {
        if (report.getId() == null) {
            report.setId(seq.getAndIncrement());
        }
        store.put(report.getId(), report);
        return report;
    }

    @Override
    public AnnualReport findById(Long id) {
        return store.get(id);
    }
}
