package com.njivt.talent.curriculum.service;

import com.njivt.talent.curriculum.domain.Adjustment;
import com.njivt.talent.curriculum.repository.AdjustmentRepository;

import java.time.LocalDateTime;
import java.util.List;

/**
 * M4 年度调整建议服务（T-041/T-042 / REQ-15 / INV-04 / AC-20/21）。
 * - add 创建 DRAFT 建议（含配套项目清单与来源链路）
 * - confirm 专业负责人审阅确认（CONFIRMED 才计入达标）
 * - annualCheck 年度交付检查：不足 4 项显式暴露缺口，不视为达标（AC-21 先证后码）
 */
public class AdjustmentService {

    /** INV-04：每年专业调整建议及配套项目清单不得少于 4 项。 */
    public static final int REQUIRED_COUNT = 4;

    private final AdjustmentRepository repo;

    public AdjustmentService(AdjustmentRepository repo) {
        this.repo = repo;
    }

    public Adjustment add(int year, String suggestion, List<String> projectList, List<String> sourceRefs) {
        Adjustment a = new Adjustment();
        a.setYear(year);
        a.setSuggestion(suggestion);
        a.setProjectList(projectList);
        a.setSourceRefs(sourceRefs);
        a.setStatus("DRAFT");
        a.setCreatedAt(LocalDateTime.now());
        return repo.save(a);
    }

    public Adjustment confirm(Long id, Long confirmerId) {
        return confirm(id, confirmerId, null);
    }

    /**
     * 确认建议。confirmerName 取自令牌 sub（可信身份），
     * 数值 confirmerId 仅为兼容保留：账号来自配置而非 sys_user 表时没有数值 id，
     * 因此确认人一律以账号名记录，避免前端伪造 id 充数。
     */
    public Adjustment confirm(Long id, Long confirmerId, String confirmerName) {
        Adjustment a = repo.findById(id);
        if (a == null) {
            throw new IllegalArgumentException("调整建议不存在: " + id);
        }
        if ("CONFIRMED".equals(a.getStatus())) {
            throw new IllegalArgumentException("该建议已确认，无需重复确认: " + id);
        }
        a.setStatus("CONFIRMED");
        a.setConfirmerId(confirmerId);
        a.setConfirmedBy(confirmerName);
        a.setConfirmedAt(LocalDateTime.now());
        return repo.save(a);
    }

    public List<Adjustment> listByYear(int year) {
        return repo.findByYear(year);
    }

    /** T-042/AC-21：年度交付检查，显式暴露缺口。 */
    public AnnualCheck annualCheck(int year) {
        int confirmed = 0;
        for (Adjustment a : repo.findByYear(year)) {
            if ("CONFIRMED".equals(a.getStatus())) {
                confirmed++;
            }
        }
        int gap = Math.max(0, REQUIRED_COUNT - confirmed);
        boolean passed = gap == 0;
        String message = passed
                ? year + " 年度已确认 " + confirmed + " 项建议及配套项目清单，达标（INV-04/AC-20）"
                : year + " 年度已确认 " + confirmed + " 项，缺口 " + gap
                + " 项（需不少于 " + REQUIRED_COUNT + " 项），不达标（AC-21）";
        return new AnnualCheck(year, confirmed, gap, passed, message);
    }

    /** 年度检查视图（缺口显式）。 */
    public static class AnnualCheck {
        private final int year;
        private final int confirmedCount;
        private final int gap;
        private final boolean passed;
        private final String message;

        public AnnualCheck(int year, int confirmedCount, int gap, boolean passed, String message) {
            this.year = year;
            this.confirmedCount = confirmedCount;
            this.gap = gap;
            this.passed = passed;
            this.message = message;
        }

        public int getYear() { return year; }
        public int getConfirmedCount() { return confirmedCount; }
        public int getGap() { return gap; }
        public boolean isPassed() { return passed; }
        public String getMessage() { return message; }
    }
}
