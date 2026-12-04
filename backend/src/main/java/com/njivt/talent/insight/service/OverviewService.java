package com.njivt.talent.insight.service;

import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 产业数据库概览 / 岗位需求洞察的聚合查询（M7+，对应原型"产业数据库概览"与"岗位需求与技能分析"）。
 *
 * <p>口径约定（ADR-03）：所有数值都由 SQL 聚合直接得出，不在应用层做抽样估算，
 * 也不允许前端二次编造；无 MySQL 时返回 available=false 并写明原因，不返回假数据。</p>
 */
public class OverviewService {

    /** AI 岗位判定口径：岗位名称匹配下列关键词（确定性、可复核）。 */
    private static final String AI_PATTERN = "算法|人工智能|机器学习|深度学习|大模型|自然语言|计算机视觉|数据挖掘|AI";
    /**
     * 城市归一化口径：region 存在"北京-朝阳区""上海·浦东"等写法，
     * 取首个分隔段并去掉尾部"市"，否则"覆盖城市数"会被区县噪声放大。
     */
    private static final String CITY_EXPR =
            "TRIM(TRAILING '市' FROM SUBSTRING_INDEX(REPLACE(REPLACE(REPLACE(p.region, '·', '-'), '/', '-'), ' ', '-'), '-', 1))";
    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    /** 月度均值/环比的最小样本量：低于该值不输出，避免个位数样本得出误导性趋势。 */
    private static final long MIN_SALARY_SAMPLES = 30;

    private final JdbcTemplate jdbc;

    public OverviewService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** 概览：总量、月度趋势、技能/城市/学历分布、薪资分位、来源渠道与最近导入批次。 */
    public Map<String, Object> summary(int months) {
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        boolean available = jdbc != null;
        out.put("available", available);
        out.put("generatedAt", LocalDateTime.now().format(TS));
        if (!available) {
            out.put("note", "当前为内存模式（APP_PERSISTENCE=memory），概览统计需连接 MySQL；请以 jdbc 模式启动后端");
            return out;
        }

        Filter all = new Filter();
        long demandTotal = number("SELECT COUNT(*) FROM recruitment_demand");
        long enterpriseTotal = number("SELECT COUNT(*) FROM `enterprise`");
        long positionTotal = number("SELECT COUNT(*) FROM `position`");
        long skillNameTotal = number("SELECT COUNT(DISTINCT skill_requirement) FROM skill"
                + " WHERE skill_requirement IS NOT NULL AND skill_requirement <> ''");
        long cityTotal = number("SELECT COUNT(DISTINCT " + CITY_EXPR + ") FROM `position` p"
                + " WHERE region IS NOT NULL AND region <> ''");
        long aiCount = number("SELECT COUNT(*) FROM `position` WHERE position_name REGEXP ?", AI_PATTERN);
        long skillRecordTotal = number("SELECT COUNT(*) FROM skill");

        out.put("demandTotal", demandTotal);
        out.put("enterpriseTotal", enterpriseTotal);
        out.put("positionTotal", positionTotal);
        out.put("skillTotal", skillNameTotal);
        out.put("skillRecordTotal", skillRecordTotal);
        out.put("cityTotal", cityTotal);
        out.put("aiPositionCount", aiCount);
        out.put("aiShare", positionTotal == 0 ? 0.0 : round1(aiCount * 100.0 / positionTotal));
        out.put("salary", salaryStats(all));
        out.put("dataUpdatedAt", text("SELECT DATE_FORMAT(MAX(collected_at), '%Y-%m-%d %H:%i') FROM recruitment_demand"));

        List<Map<String, Object>> monthly = monthly(all, months);
        out.put("monthly", monthly);
        out.put("monthOverMonth", monthOverMonth(monthly));
        out.put("skillTop", skillTop(cityKeywordFilter(null, null), 12, skillRecordTotal));
        out.put("cityTop", cityTop(all, 10, demandTotal));
        out.put("education", educationDist(all, demandTotal));
        out.put("sources", sources());
        out.put("recentRuns", recentRuns(6));
        out.put("sourceChannels", number("SELECT COUNT(DISTINCT source_channel) FROM recruitment_demand"));
        return out;
    }

    /** 岗位需求与技能分析：筛选条件下的 KPI、趋势、城市/技能分布与明细行。 */
    public Map<String, Object> demand(String city, String education, String keyword, int limit) {
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        boolean available = jdbc != null;
        out.put("available", available);
        out.put("generatedAt", LocalDateTime.now().format(TS));
        out.put("appliedCity", blankToNull(city));
        out.put("appliedEducation", blankToNull(education));
        out.put("appliedKeyword", blankToNull(keyword));
        if (!available) {
            out.put("note", "当前为内存模式（APP_PERSISTENCE=memory），需求洞察需连接 MySQL");
            return out;
        }

        Filter f = new Filter().city(city).keyword(keyword).education(education);
        long demandTotal = number("SELECT COUNT(*)" + FROM + f.where(), f.args());
        long positionTotal = number("SELECT COUNT(DISTINCT d.position_id)" + FROM + f.where(), f.args());
        long cityTotal = number("SELECT COUNT(DISTINCT " + CITY_EXPR + ")" + FROM + f.where()
                + " AND p.region <> ''", f.args());
        long headcount = number("SELECT COALESCE(SUM(d.headcount),0)" + FROM + f.where(), f.args());

        Filter skillFilter = cityKeywordFilter(city, keyword);
        long skillTotal = number("SELECT COUNT(DISTINCT s.skill_requirement)"
                + " FROM skill s JOIN `position` p ON p.id = s.position_id" + skillFilter.where()
                + " AND s.skill_requirement IS NOT NULL AND s.skill_requirement <> ''", skillFilter.args());

        out.put("demandTotal", demandTotal);
        out.put("positionTotal", positionTotal);
        out.put("cityTotal", cityTotal);
        out.put("skillTotal", skillTotal);
        out.put("headcountTotal", headcount);
        out.put("salary", salaryStats(f));
        out.put("monthly", monthly(f, 12));
        out.put("cityTop", cityTop(f, 8, demandTotal));
        out.put("skillTop", skillTop(skillFilter, 10, number("SELECT COUNT(*) FROM skill")));
        out.put("education", educationDist(f, demandTotal));
        out.put("rows", rows(f, limit));
        out.put("cities", cityOptions());
        out.put("educations", educationOptions());
        return out;
    }

    /** 城市下拉：取真实出现过的城市，按需求量降序。 */
    public List<String> cityOptions() {
        if (jdbc == null) {
            return new ArrayList<String>();
        }
        return jdbc.queryForList("SELECT " + CITY_EXPR + " city FROM `position` p"
                + " WHERE p.region IS NOT NULL AND p.region <> '' GROUP BY 1 HAVING city <> ''"
                + " ORDER BY COUNT(*) DESC LIMIT 30", String.class);
    }

    /** 学历下拉：取真实出现过的学历值。 */
    public List<String> educationOptions() {
        if (jdbc == null) {
            return new ArrayList<String>();
        }
        return jdbc.queryForList("SELECT education FROM recruitment_demand"
                + " WHERE education IS NOT NULL AND education <> '' GROUP BY education"
                + " ORDER BY COUNT(*) DESC LIMIT 12", String.class);
    }

    // ------------------------------------------------------------------ queries

    private static final String FROM = " FROM recruitment_demand d JOIN `position` p ON p.id = d.position_id";

    private List<Map<String, Object>> monthly(Filter f, int months) {
        int window = Math.max(1, Math.min(months, 36));
        LocalDate from = monthlyAnchor().minusMonths(window);
        List<Object> args = new ArrayList<Object>(Arrays.asList(f.args()));
        args.add(from.toString());
        args.add(window);
        List<Map<String, Object>> rows = jdbc.query(
                "SELECT DATE_FORMAT(d.demand_date, '%Y-%m') period, COUNT(*) demand,"
                        + " COUNT(CASE WHEN d.salary_min IS NOT NULL AND d.salary_max IS NOT NULL"
                        + " AND d.salary_min > 0 THEN 1 END) salary_n,"
                        + " ROUND(AVG(CASE WHEN d.salary_min IS NOT NULL AND d.salary_max IS NOT NULL"
                        + " AND d.salary_min > 0 THEN (d.salary_min + d.salary_max) / 2 END), 0) salary"
                        + FROM + f.where() + " AND d.demand_date IS NOT NULL AND d.demand_date >= ?"
                        + " GROUP BY 1 ORDER BY 1 DESC LIMIT ?",
                (rs, i) -> {
                    Map<String, Object> row = new LinkedHashMap<String, Object>();
                    row.put("period", rs.getString("period"));
                    row.put("demand", rs.getLong("demand"));
                    long salaryN = rs.getLong("salary_n");
                    BigDecimal salary = rs.getBigDecimal("salary");
                    // 样本过少的月份不给均值：3~5 条记录算出的"月均薪"不具备统计意义（ADR-03 只用确定性统计，不制造假象）
                    row.put("salary", salary == null || salaryN < MIN_SALARY_SAMPLES ? null : salary.doubleValue());
                    row.put("salarySamples", salaryN);
                    return row;
                }, args.toArray());
        java.util.Collections.reverse(rows);
        return rows;
    }

    private List<Map<String, Object>> skillTop(Filter f, int limit, long base) {
        List<Object> args = new ArrayList<Object>(Arrays.asList(f.args()));
        args.add(limit);
        return jdbc.query("SELECT s.skill_requirement name, COUNT(*) c"
                        + " FROM skill s JOIN `position` p ON p.id = s.position_id" + f.where()
                        + " AND s.skill_requirement IS NOT NULL AND s.skill_requirement <> ''"
                        + " GROUP BY 1 ORDER BY c DESC, name LIMIT ?",
                (rs, i) -> {
                    Map<String, Object> row = new LinkedHashMap<String, Object>();
                    long count = rs.getLong("c");
                    row.put("name", rs.getString("name"));
                    row.put("count", count);
                    row.put("share", base == 0 ? 0.0 : round1(count * 100.0 / base));
                    return row;
                }, args.toArray());
    }

    private List<Map<String, Object>> cityTop(Filter f, int limit, long base) {
        List<Object> args = new ArrayList<Object>(Arrays.asList(f.args()));
        args.add(limit);
        return jdbc.query("SELECT COALESCE(NULLIF(" + CITY_EXPR + ", ''), '未标注') name, COUNT(*) c" + FROM + f.where()
                        + " GROUP BY 1 ORDER BY c DESC LIMIT ?",
                (rs, i) -> {
                    Map<String, Object> row = new LinkedHashMap<String, Object>();
                    long count = rs.getLong("c");
                    row.put("name", rs.getString("name"));
                    row.put("count", count);
                    row.put("share", base == 0 ? 0.0 : round1(count * 100.0 / base));
                    return row;
                }, args.toArray());
    }

    private List<Map<String, Object>> educationDist(Filter f, long base) {
        return jdbc.query("SELECT COALESCE(NULLIF(d.education, ''), '未标注') name, COUNT(*) c" + FROM + f.where()
                        + " GROUP BY 1 ORDER BY c DESC",
                (rs, i) -> {
                    Map<String, Object> row = new LinkedHashMap<String, Object>();
                    long count = rs.getLong("c");
                    row.put("name", rs.getString("name"));
                    row.put("count", count);
                    row.put("share", base == 0 ? 0.0 : round1(count * 100.0 / base));
                    return row;
                }, f.args());
    }

    private List<Map<String, Object>> rows(Filter f, int limit) {
        int size = Math.max(1, Math.min(limit, 200));
        List<Object> args = new ArrayList<Object>(Arrays.asList(f.args()));
        args.add(size);
        return jdbc.query("SELECT p.position_name name, COALESCE(NULLIF(" + CITY_EXPR + ", ''), '—') city,"
                        + " COALESCE(NULLIF(d.education, ''), '—') education,"
                        + " COALESCE(NULLIF(d.experience, ''), '—') experience,"
                        + " d.salary_min, d.salary_max, DATE_FORMAT(d.demand_date, '%Y-%m-%d') demand_date,"
                        + " (SELECT SUBSTRING_INDEX(GROUP_CONCAT(DISTINCT s.skill_requirement), ',', 4)"
                        + "  FROM skill s WHERE s.position_id = p.id) skills"
                        + FROM + f.where() + " ORDER BY d.demand_date DESC, d.id DESC LIMIT ?",
                (rs, i) -> {
                    Map<String, Object> row = new LinkedHashMap<String, Object>();
                    row.put("name", rs.getString("name"));
                    row.put("city", rs.getString("city"));
                    row.put("education", rs.getString("education"));
                    row.put("experience", rs.getString("experience"));
                    BigDecimal min = rs.getBigDecimal("salary_min");
                    BigDecimal max = rs.getBigDecimal("salary_max");
                    row.put("salaryMin", min == null ? null : min.doubleValue());
                    row.put("salaryMax", max == null ? null : max.doubleValue());
                    row.put("salaryText", salaryText(min, max));
                    row.put("demandDate", rs.getString("demand_date"));
                    row.put("skills", rs.getString("skills"));
                    return row;
                }, args.toArray());
    }

    private Map<String, Object> salaryStats(Filter f) {
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        String sql = "SELECT MIN(v) lo, MAX(v) hi, ROUND(AVG(v), 2) avg_v,"
                + " ROUND(AVG(CASE WHEN rn BETWEEN cnt * 0.24 AND cnt * 0.26 THEN v END), 0) p25,"
                + " ROUND(AVG(CASE WHEN rn BETWEEN cnt * 0.49 AND cnt * 0.51 THEN v END), 0) p50,"
                + " ROUND(AVG(CASE WHEN rn BETWEEN cnt * 0.74 AND cnt * 0.76 THEN v END), 0) p75,"
                + " MAX(cnt) samples"
                + " FROM (SELECT v, ROW_NUMBER() OVER (ORDER BY v) rn, COUNT(*) OVER () cnt FROM"
                + "  (SELECT (d.salary_min + d.salary_max) / 2 v" + FROM + f.where()
                + "    AND d.salary_min IS NOT NULL AND d.salary_max IS NOT NULL AND d.salary_min > 0) s) t";
        List<Map<String, Object>> list = jdbc.query(sql, (rs, i) -> {
            Map<String, Object> row = new LinkedHashMap<String, Object>();
            row.put("min", rs.getBigDecimal("lo") == null ? null : rs.getBigDecimal("lo").doubleValue());
            row.put("max", rs.getBigDecimal("hi") == null ? null : rs.getBigDecimal("hi").doubleValue());
            row.put("avg", rs.getBigDecimal("avg_v") == null ? null : rs.getBigDecimal("avg_v").doubleValue());
            row.put("p25", rs.getBigDecimal("p25") == null ? null : rs.getBigDecimal("p25").doubleValue());
            row.put("median", rs.getBigDecimal("p50") == null ? null : rs.getBigDecimal("p50").doubleValue());
            row.put("p75", rs.getBigDecimal("p75") == null ? null : rs.getBigDecimal("p75").doubleValue());
            row.put("samples", rs.getLong("samples"));
            return row;
        }, f.args());
        if (list.isEmpty() || list.get(0).get("samples") == null || ((Long) list.get(0).get("samples")) == 0) {
            out.put("available", false);
            out.put("note", "当前筛选条件下没有同时具备薪资上下限的记录，无法计算薪资分位");
            return out;
        }
        out.put("available", true);
        out.putAll(list.get(0));
        return out;
    }

    private List<Map<String, Object>> sources() {
        return jdbc.query("SELECT source_channel name, COUNT(*) c FROM recruitment_demand"
                        + " GROUP BY 1 ORDER BY c DESC LIMIT 5",
                (rs, i) -> {
                    Map<String, Object> row = new LinkedHashMap<String, Object>();
                    row.put("name", rs.getString("name"));
                    row.put("count", rs.getLong("c"));
                    return row;
                });
    }

    private List<Map<String, Object>> recentRuns(int limit) {
        return jdbc.query("SELECT r.id, t.task_name taskName, r.adapter, r.status, r.fetched_count fetched,"
                        + " r.inserted_count inserted, r.duplicate_count duplicated, r.rejected_count rejected,"
                        + " DATE_FORMAT(COALESCE(r.finished_at, r.started_at), '%Y-%m-%d %H:%i') finishedAt"
                        + " FROM collection_run r JOIN collection_task t ON t.id = r.task_id"
                        + " ORDER BY r.id DESC LIMIT ?",
                (rs, i) -> {
                    Map<String, Object> row = new LinkedHashMap<String, Object>();
                    row.put("id", rs.getLong("id"));
                    row.put("taskName", rs.getString("taskName"));
                    row.put("adapter", rs.getString("adapter"));
                    row.put("status", rs.getString("status"));
                    row.put("fetched", rs.getInt("fetched"));
                    row.put("inserted", rs.getInt("inserted"));
                    row.put("duplicated", rs.getInt("duplicated"));
                    row.put("rejected", rs.getInt("rejected"));
                    row.put("finishedAt", rs.getString("finishedAt"));
                    return row;
                }, limit);
    }

    // ------------------------------------------------------------------ helpers

    /** 趋势窗口锚点：取库内最新需求日期；无日期时退回今天（不让趋势静默变空）。 */
    private LocalDate monthlyAnchor() {
        String latest = jdbc.queryForObject(
                "SELECT DATE_FORMAT(MAX(demand_date), '%Y-%m-%d') FROM recruitment_demand", String.class);
        return latest == null ? LocalDate.now() : LocalDate.parse(latest);
    }

    private Filter cityKeywordFilter(String city, String keyword) {
        return new Filter().city(city).keyword(keyword);
    }

    private Double monthOverMonth(List<Map<String, Object>> monthly) {
        if (monthly.size() < 2) {
            return null;
        }
        long last = ((Number) monthly.get(monthly.size() - 1).get("demand")).longValue();
        long prev = ((Number) monthly.get(monthly.size() - 2).get("demand")).longValue();
        // 基期样本过小时不给环比（如 3 条→5 条会得出 +66.7% 的失真结论）
        if (prev < 100) {
            return null;
        }
        return round1((last - prev) * 100.0 / prev);
    }

    private String salaryText(BigDecimal min, BigDecimal max) {
        if (min == null && max == null) {
            return "面议";
        }
        if (min != null && max != null) {
            return Math.round(min.doubleValue()) + "-" + Math.round(max.doubleValue());
        }
        BigDecimal only = min == null ? max : min;
        return Math.round(only.doubleValue()) + (min == null ? " 以下" : " 以上");
    }

    private long number(String sql, Object... args) {
        Long v = jdbc.queryForObject(sql, Long.class, args);
        return v == null ? 0L : v;
    }

    private String text(String sql) {
        return jdbc.queryForObject(sql, String.class);
    }

    private static double round1(double v) {
        return Math.round(v * 10) / 10.0;
    }

    private static String blankToNull(String v) {
        return v == null || v.trim().isEmpty() ? null : v.trim();
    }

    /** 条件构造器：只拼占位符，参数按序收集，杜绝字符串拼接注入。 */
    private static final class Filter {
        private final StringBuilder where = new StringBuilder(" WHERE 1=1");
        private final List<Object> args = new ArrayList<Object>();

        Filter city(String city) {
            String v = blankToNull(city);
            if (v != null) {
                where.append(" AND " + CITY_EXPR + " = ?");
                args.add(v);
            }
            return this;
        }

        Filter education(String education) {
            String v = blankToNull(education);
            if (v != null) {
                where.append(" AND d.education = ?");
                args.add(v);
            }
            return this;
        }

        Filter keyword(String keyword) {
            String v = blankToNull(keyword);
            if (v != null) {
                where.append(" AND p.position_name LIKE ?");
                args.add("%" + v + "%");
            }
            return this;
        }

        String where() {
            return where.toString();
        }

        Object[] args() {
            return args.toArray();
        }
    }
}
