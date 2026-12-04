package com.njivt.talent.curriculum.service;

import com.njivt.talent.common.exception.BusinessException;
import com.njivt.talent.common.exception.ErrorCode;
import com.njivt.talent.curriculum.domain.Adjustment;
import com.njivt.talent.curriculum.repository.AdjustmentRepository;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 从真实采集数据派生专业调整建议（INV-04：每年不少于 4 项；INV-11：建议可追溯）。
 *
 * <p>口径全部确定性：先按技能需求量降序，再检查现有知识点是否覆盖该技能；
 * 未覆盖 → 建议"新增课程模块"（ADD），已覆盖但需求量大 → 建议"强化考核与案例"（MODIFY）。
 * 优先级按需求规模排名给出（前 2 名 HIGH，其余 MEDIUM），不做人工臆断，也不生成无依据的建议。</p>
 *
 * <p>幂等：同一年度已存在同文本建议时跳过，重复点击不会产生重复项。</p>
 */
public class AdjustmentDerivationService {

    /** 单次派生最多新增的建议数（ADD 4 + MODIFY 3，保证 INV-04 的 4 项下限）。 */
    private static final int ADD_LIMIT = 4;
    private static final int MODIFY_LIMIT = 3;
    private static final String DEFAULT_MAJOR = "软件工程";

    private final JdbcTemplate jdbc;
    private final AdjustmentRepository repository;

    public AdjustmentDerivationService(JdbcTemplate jdbc, AdjustmentRepository repository) {
        this.jdbc = jdbc;
        this.repository = repository;
    }

    public Map<String, Object> derive(int year, String targetMajor) {
        if (jdbc == null) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR,
                    "当前为内存模式（APP_PERSISTENCE=memory），调整建议派生依赖已入库的采集数据，请以 jdbc 模式启动");
        }
        String major = targetMajor == null || targetMajor.trim().isEmpty() ? DEFAULT_MAJOR : targetMajor.trim();
        Set<String> existing = new LinkedHashSet<String>();
        for (Adjustment a : repository.findByYear(year)) {
            existing.add(a.getSuggestion());
        }
        long skillRecords = number("SELECT COUNT(*) FROM skill");
        long points = number("SELECT COUNT(*) FROM knowledge_point");

        List<Adjustment> created = new ArrayList<Adjustment>();
        int skipped = 0;

        // 规则一：需求量大但现有知识点未覆盖的技能 → 新增课程模块
        List<Map<String, Object>> uncovered = jdbc.queryForList(
                "SELECT s.skill_requirement name, COUNT(*) c FROM skill s"
                        + " WHERE s.skill_requirement IS NOT NULL AND s.skill_requirement <> ''"
                        + " AND NOT EXISTS (SELECT 1 FROM knowledge_point k"
                        + "   WHERE k.point_name LIKE CONCAT('%', s.skill_requirement, '%'))"
                        + " GROUP BY s.skill_requirement ORDER BY c DESC, name LIMIT " + ADD_LIMIT);
        for (int i = 0; i < uncovered.size(); i++) {
            Map<String, Object> row = uncovered.get(i);
            String skill = String.valueOf(row.get("name"));
            long count = ((Number) row.get("c")).longValue();
            String suggestion = "新增「" + skill + "」课程模块与实训项目";
            if (existing.contains(suggestion)) {
                skipped++;
                continue;
            }
            Adjustment a = build(year, "ADD", i < 2 ? "HIGH" : "MEDIUM", major, suggestion,
                    "岗位技能需求 " + count + " 次（占技能记录 " + pct(count, skillRecords) + "%），"
                            + "现有 " + points + " 个知识点均未覆盖该技能",
                    Arrays.asList("修订课程大纲：增加 " + skill + " 模块", "配套实训项目 1 个", "师资专项培训 1 次"));
            created.add(repository.save(a));
        }

        // 规则二：已有知识点覆盖但需求最集中的技能 → 强化过程性考核与项目案例
        List<Map<String, Object>> covered = jdbc.queryForList(
                "SELECT s.skill_requirement name, COUNT(*) c,"
                        + " (SELECT GROUP_CONCAT(DISTINCT k.point_name ORDER BY k.point_name SEPARATOR '、')"
                        + "  FROM knowledge_point k WHERE k.point_name LIKE CONCAT('%', s.skill_requirement, '%')) points"
                        + " FROM skill s WHERE s.skill_requirement IS NOT NULL AND s.skill_requirement <> ''"
                        + " GROUP BY s.skill_requirement HAVING points IS NOT NULL"
                        + " ORDER BY c DESC, name LIMIT " + MODIFY_LIMIT);
        for (int i = 0; i < covered.size(); i++) {
            Map<String, Object> row = covered.get(i);
            String skill = String.valueOf(row.get("name"));
            long count = ((Number) row.get("c")).longValue();
            String pointNames = String.valueOf(row.get("points"));
            String suggestion = "将「" + skill + "」纳入课程过程性考核与项目案例";
            if (existing.contains(suggestion)) {
                skipped++;
                continue;
            }
            Adjustment a = build(year, "MODIFY", i == 0 ? "HIGH" : "MEDIUM", major, suggestion,
                    "岗位技能需求 " + count + " 次（占技能记录 " + pct(count, skillRecords) + "%），"
                            + "已由知识点「" + pointNames + "」覆盖，需强化考核与案例",
                    Arrays.asList("在 " + pointNames + " 中增加考核点", "补充企业真实项目案例 1 个"));
            created.add(repository.save(a));
        }

        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("year", year);
        out.put("created", created.size());
        out.put("skipped", skipped);
        out.put("skillRecords", skillRecords);
        out.put("knowledgePoints", points);
        out.put("items", created);
        if (created.isEmpty() && skipped > 0) {
            out.put("note", "本年度建议已与当前数据一致，无新增（重复派生被跳过，保证不重复入库）");
        }
        if (uncovered.isEmpty() && covered.isEmpty()) {
            out.put("note", "技能表尚无可用记录，无法派生建议：请先执行一次数据采集");
        }
        return out;
    }

    private Adjustment build(int year, String changeType, String priority, String major,
                             String suggestion, String basis, List<String> projects) {
        Adjustment a = new Adjustment();
        a.setYear(year);
        a.setChangeType(changeType);
        a.setPriority(priority);
        a.setTargetMajor(major);
        a.setSuggestion(suggestion);
        a.setBasis(basis);
        a.setProjectList(projects);
        a.setSourceRefs(Arrays.asList(
                "skill 表按 skill_requirement 聚合（采集批次入库数据）",
                "knowledge_point 覆盖检查（知识点 " + number("SELECT COUNT(*) FROM knowledge_point") + " 个）"));
        a.setStatus("DRAFT");
        return a;
    }

    private long number(String sql) {
        Long v = jdbc.queryForObject(sql, Long.class);
        return v == null ? 0L : v;
    }

    private static String pct(long part, long total) {
        if (total <= 0) {
            return "0.0";
        }
        return String.valueOf(Math.round(part * 1000.0 / total) / 10.0);
    }
}
