package com.njivt.talent.curriculum.repository;

import com.njivt.talent.curriculum.domain.AnnualReport;

public interface ReportRepository {
    AnnualReport save(AnnualReport report);
    AnnualReport findById(Long id);
}
