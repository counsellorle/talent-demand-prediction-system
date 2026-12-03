package com.njivt.talent.common.persistence;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * JDBC 仓储公共支撑（M7 持久化）。
 * 职责：统一主键回填、JSON 序列化、Date/LocalDateTime 与 SQL 类型的转换，
 *      避免每个仓储重复实现易错细节（如 GeneratedKeyHolder 用法）。
 * 说明：不引入 ORM 映射魔法，SQL 与列名显式可见，便于按 db-design 核对。
 */
public class JdbcSupport {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    protected final JdbcTemplate jdbc;

    public JdbcSupport(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public JdbcTemplate jdbc() {
        return jdbc;
    }

    /** 插入并返回自增主键。 */
    public long insert(String sql, final Object... args) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            for (int i = 0; i < args.length; i++) {
                ps.setObject(i + 1, args[i]);
            }
            return ps;
        }, keyHolder);
        Number key = keyHolder.getKey();
        if (key == null) {
            throw new IllegalStateException("插入未返回主键: " + sql);
        }
        return key.longValue();
    }

    public int update(String sql, Object... args) {
        return jdbc.update(sql, args);
    }

    public String json(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return MAPPER.writeValueAsString(value);
        } catch (Exception e) {
            throw new IllegalStateException("JSON 序列化失败: " + value, e);
        }
    }

    public <T> List<T> parseList(String json, Class<T> type) {
        if (json == null || json.trim().isEmpty()) {
            return new ArrayList<T>();
        }
        try {
            return MAPPER.readValue(json,
                    MAPPER.getTypeFactory().constructCollectionType(List.class, type));
        } catch (Exception e) {
            // 历史脏数据不应导致整个列表查询失败：按空列表处理并在调用方可观测
            return new ArrayList<T>();
        }
    }

    /** 解析 "格式 -> 路径" 映射（报告 file_urls）。格式非法按空映射处理，不使查询整体失败。 */
    public java.util.Map<String, String> parseStringMap(String json) {
        if (json == null || json.trim().isEmpty()) {
            return new java.util.LinkedHashMap<String, String>();
        }
        try {
            return MAPPER.readValue(json,
                    new com.fasterxml.jackson.core.type.TypeReference<java.util.LinkedHashMap<String, String>>() {
                    });
        } catch (Exception e) {
            return new java.util.LinkedHashMap<String, String>();
        }
    }

    public static Timestamp ts(Date date) {
        return date == null ? null : new Timestamp(date.getTime());
    }

    public static Date date(Timestamp ts) {
        return ts == null ? null : new Date(ts.getTime());
    }

    public static Timestamp ts(LocalDateTime value) {
        return value == null ? null : Timestamp.valueOf(value);
    }

    public static LocalDateTime localDateTime(Timestamp ts) {
        return ts == null ? null : ts.toLocalDateTime();
    }

    /** 解析 prediction_model 主键：不存在则登记，保证 prediction_result.model_id 语义有效。 */
    public long resolveModelId(String modelCode, String modelVersion) {
        String code = (modelCode == null || modelCode.trim().isEmpty()) ? "DEFAULT_TREND_MODEL" : modelCode.trim();
        List<Long> ids = jdbc.queryForList(
                "SELECT id FROM prediction_model WHERE model_code = ?", Long.class, code);
        if (!ids.isEmpty()) {
            return ids.get(0);
        }
        try {
            return insert("INSERT INTO prediction_model(model_code, model_name, model_version, enabled) VALUES(?,?,?,1)",
                    code, code, modelVersion == null ? "v1" : modelVersion);
        } catch (org.springframework.dao.DuplicateKeyException e) {
            List<Long> again = jdbc.queryForList(
                    "SELECT id FROM prediction_model WHERE model_code = ?", Long.class, code);
            return again.isEmpty() ? 0L : again.get(0);
        }
    }
}
