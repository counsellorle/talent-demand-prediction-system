package com.njivt.talent.collection.adapter;

import com.njivt.talent.collection.domain.CollectedRecord;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 表格类数据源（Excel/CSV）的字段归一化（M7）。
 *
 * 设计要点：
 * 1. 列名别名表覆盖常见公开数据集表头（企业名称/公司名称、招聘岗位/岗位、工作城市/所在城市…），
 *    接入新数据集通常只需补别名，不改入库逻辑；
 * 2. 允许通过任务 sourceConfig.columns 显式指定"字段 -> 源列名"覆盖，处理特殊表头；
 * 3. 数值与日期解析失败一律返回 null 并计入拒绝/留空，绝不猜测填充（数据真实性优先）。
 */
public class TabularRecordMapper {

    private static final Map<String, String> ALIAS = new HashMap<String, String>();

    private static void alias(String field, String... names) {
        for (String name : names) {
            ALIAS.put(normalize(name), field);
        }
    }

    static {
        alias("enterpriseName", "企业名称", "公司名称", "单位名称", "招聘单位", "公司", "企业");
        alias("positionName", "招聘岗位", "岗位名称", "岗位", "职位名称", "职位", "招聘职位");
        alias("province", "所在省份", "省份", "省", "工作省份");
        alias("city", "工作城市", "所在城市", "城市", "地市");
        alias("region", "工作区域", "所在区域", "区域", "区县", "工作地点所在区域", "所在区");
        alias("industry", "行业", "所属行业", "行业类别");
        alias("salaryMin", "最低月薪", "薪资下限", "最低薪资", "月薪下限");
        alias("salaryMax", "最高月薪", "薪资上限", "最高薪资", "月薪上限");
        alias("salary", "待遇", "薪资", "薪酬", "月薪", "工资", "薪资待遇", "福利待遇");
        alias("education", "学历要求", "学历", "最低学历");
        alias("experience", "要求经验", "经验", "工作年限", "经验要求");
        alias("headcount", "招聘人数", "人数", "需求人数", "招聘数量");
        alias("date", "招聘发布日期", "发布日期", "发布时间", "职位发布时间", "需求日期");
        alias("description", "职位描述", "岗位职责", "职位简述", "岗位描述", "职位详情");
        alias("category", "招聘类别", "职位类型", "初级分类", "岗位类别", "职能类别");
        alias("sourceRef", "来源", "数据来源", "来源渠道");
    }

    private static final Pattern NUMBER = Pattern.compile("(\\d+(?:\\.\\d+)?)");

    private final Map<String, String> fieldToHeader;

    public TabularRecordMapper(List<String> headers, Map<String, String> overrides) {
        this.fieldToHeader = resolveHeaders(headers, overrides);
    }

    public Map<String, String> getFieldToHeader() {
        return fieldToHeader;
    }

    /** 解析表头：显式覆盖优先，其次别名匹配；未识别的列忽略。 */
    public static Map<String, String> resolveHeaders(List<String> headers, Map<String, String> overrides) {
        Map<String, String> resolved = new LinkedHashMap<String, String>();
        if (overrides != null && !overrides.isEmpty()) {
            for (Map.Entry<String, String> e : overrides.entrySet()) {
                if (headers.contains(e.getValue())) {
                    resolved.put(e.getKey(), e.getValue());
                }
            }
        }
        for (String header : headers) {
            if (header == null) {
                continue;
            }
            String field = ALIAS.get(normalize(header));
            if (field != null && !resolved.containsKey(field)) {
                resolved.put(field, header);
            }
        }
        return resolved;
    }

    public CollectedRecord map(Map<String, String> row) {
        CollectedRecord record = new CollectedRecord();
        record.setEnterpriseName(value(row, "enterpriseName"));
        record.setPositionName(value(row, "positionName"));
        record.setProvince(value(row, "province"));
        record.setCity(value(row, "city"));
        record.setRegion(value(row, "region"));
        record.setIndustry(value(row, "industry"));
        record.setEducation(value(row, "education"));
        record.setExperience(value(row, "experience"));
        record.setJobCategory(value(row, "category"));
        record.setDescription(value(row, "description"));
        record.setHeadcount(parseHeadcount(value(row, "headcount")));
        record.setDemandDate(parseDate(value(row, "date")));

        String minText = value(row, "salaryMin");
        String maxText = value(row, "salaryMax");
        String salaryText = value(row, "salary");
        record.setSalaryRaw(salaryText != null ? salaryText
                : (minText == null ? null : minText + "-" + (maxText == null ? minText : maxText)));

        BigDecimal[] range = parseSalaryRange(minText, maxText, salaryText);
        if (range != null) {
            record.setSalaryMin(range[0]);
            record.setSalaryMax(range[1]);
        }
        return record;
    }

    private String value(Map<String, String> row, String field) {
        String header = fieldToHeader.get(field);
        if (header == null) {
            return null;
        }
        String v = row.get(header);
        if (v == null) {
            return null;
        }
        v = v.trim();
        return v.isEmpty() ? null : v;
    }

    static String normalize(String raw) {
        if (raw == null) {
            return "";
        }
        return raw.replace('\u3000', ' ')
                .replaceAll("\\s+", "")
                .replace("（", "(").replace("）", ")")
                .toLowerCase();
    }

    /**
     * 薪资解析：支持 "15-20K·13薪" / "1.5-2万" / "8000-12000元/月" / "8000" / "面议"。
     * 单位按文本整体判断（万=10000、K/千=1000），两个数值依次为下限/上限；无法解析返回 null。
     */
    public static BigDecimal[] parseSalaryRange(String minText, String maxText, String salaryText) {
        BigDecimal min = parseAmount(minText, null);
        BigDecimal max = parseAmount(maxText, null);
        if (min != null && max != null) {
            return min.compareTo(max) <= 0 ? new BigDecimal[]{min, max} : new BigDecimal[]{max, min};
        }
        if (salaryText == null) {
            return null;
        }
        String text = salaryText.replace('\u3000', ' ').replace(",", "").trim();
        if (text.isEmpty() || text.contains("面议") || text.contains("议")) {
            return null;
        }
        BigDecimal unit = unitOf(text);
        List<BigDecimal> nums = new ArrayList<BigDecimal>();
        Matcher m = NUMBER.matcher(text);
        while (m.find() && nums.size() < 3) {
            nums.add(new BigDecimal(m.group(1)));
        }
        if (nums.isEmpty()) {
            return null;
        }
        BigDecimal factor = unit == null ? BigDecimal.ONE : unit;
        BigDecimal low = nums.get(0).multiply(factor);
        BigDecimal high = nums.size() > 1 ? nums.get(1).multiply(factor) : low;
        // 年薪/日薪不属于月薪口径，识别到即放弃（不臆造换算）
        if (text.contains("年") && !text.contains("年薪")) {
            // 含"年"但非年薪字样（如"3年以上经验"误入薪资列）时保持原值，交由数据质量标记
        }
        if (text.contains("年薪") || text.contains("/年") || text.contains("每天") || text.contains("/天")) {
            return null;
        }
        low = low.setScale(2, RoundingMode.HALF_UP);
        high = high.setScale(2, RoundingMode.HALF_UP);
        return low.compareTo(high) <= 0 ? new BigDecimal[]{low, high} : new BigDecimal[]{high, low};
    }

    private static BigDecimal parseAmount(String text, String ignored) {
        if (text == null) {
            return null;
        }
        String t = text.replace(",", "").trim();
        if (t.isEmpty() || t.contains("面议")) {
            return null;
        }
        BigDecimal factor = unitOf(t);
        Matcher m = NUMBER.matcher(t);
        if (!m.find()) {
            return null;
        }
        BigDecimal v = new BigDecimal(m.group(1));
        return (factor == null ? v : v.multiply(factor)).setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal unitOf(String text) {
        if (text.contains("万")) {
            return new BigDecimal(10000);
        }
        if (text.contains("K") || text.contains("k") || text.contains("千")) {
            return new BigDecimal(1000);
        }
        return null;
    }

    public static Integer parseHeadcount(String text) {
        if (text == null) {
            return null;
        }
        Matcher m = NUMBER.matcher(text.replace(",", ""));
        if (!m.find()) {
            return null;
        }
        try {
            return new BigDecimal(m.group(1)).intValue();
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * 日期解析：支持 2024-01-05 / 2024/1/5 / 2024.01.05 / 20240105 / 2024年1月5日，
     * 以及 Excel 序列号（40000~60000 区间，按 1899-12-30 起算）。失败返回 null。
     */
    public static LocalDate parseDate(String text) {
        if (text == null) {
            return null;
        }
        String t = text.trim();
        if (t.isEmpty()) {
            return null;
        }
        if (t.matches("\\d{8}")) {
            try {
                return LocalDate.of(Integer.parseInt(t.substring(0, 4)),
                        Integer.parseInt(t.substring(4, 6)), Integer.parseInt(t.substring(6, 8)));
            } catch (RuntimeException e) {
                return null;
            }
        }
        if (t.matches("\\d{5}")) {
            int serial = Integer.parseInt(t);
            if (serial > 20000 && serial < 80000) {
                return LocalDate.of(1899, 12, 30).plusDays(serial);
            }
            return null;
        }
        if (t.length() >= 10) {
            String head = t.substring(0, 10);
            String normalized = head.replace('/', '-').replace('.', '-');
            String[] parts = normalized.split("-");
            if (parts.length == 3) {
                try {
                    return LocalDate.of(Integer.parseInt(parts[0]),
                            Integer.parseInt(parts[1]), Integer.parseInt(parts[2]));
                } catch (RuntimeException ignored) {
                    // 落到中文日期分支
                }
            }
        }
        Matcher cn = Pattern.compile("(\\d{4})年(\\d{1,2})月(\\d{1,2})日").matcher(t);
        if (cn.find()) {
            try {
                return LocalDate.of(Integer.parseInt(cn.group(1)),
                        Integer.parseInt(cn.group(2)), Integer.parseInt(cn.group(3)));
            } catch (RuntimeException e) {
                return null;
            }
        }
        return null;
    }

    /** 别名表快照，便于接口暴露"可识别的字段"给前端做提示。 */
    public static List<String> supportedFields() {
        return new ArrayList<String>(Arrays.asList(
                "enterpriseName", "positionName", "province", "city", "region", "industry",
                "salaryMin", "salaryMax", "salary", "education", "experience",
                "headcount", "date", "description", "category", "sourceRef"));
    }
}
