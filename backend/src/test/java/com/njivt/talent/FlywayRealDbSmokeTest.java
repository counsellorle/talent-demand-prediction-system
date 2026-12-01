package com.njivt.talent;

import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 真实 MySQL 迁移冒烟（T-026/T-009~011）：验证 Flyway 迁移脚本在 MySQL 8 上可执行、
 * 关键表与字段就位。仅在提供 DB_URL/DB_USER/DB_PASSWORD 环境变量时运行。
 * 由外部脚本先执行 mvn flyway:migrate 或应用启动迁移，本测试只校验结果。
 */
class FlywayRealDbSmokeTest {

    @Test
    void migratedTablesExist_whenRealDbConfigured() throws Exception {
        String url = System.getenv("DB_URL");
        String user = System.getenv("DB_USER");
        String password = System.getenv("DB_PASSWORD");
        if (url == null || url.isEmpty()) {
            // 无真实 DB 环境时跳过（测试内软跳过，不 Mark）
            System.out.println("SKIP: DB_URL 未设置，跳过真实库校验");
            return;
        }
        try (Connection conn = DriverManager.getConnection(url, user, password)) {
            List<String> tables = new ArrayList<>();
            try (ResultSet rs = conn.getMetaData().getTables(
                    null, null, "%", new String[]{"TABLE"})) {
                while (rs.next()) tables.add(rs.getString("TABLE_NAME"));
            }
            assertTrue(tables.contains("schema_meta"), "V1 schema_meta 应已迁移");
            assertTrue(tables.contains("skill_embedding"), "V2 skill_embedding 应已迁移");
            assertTrue(tables.contains("skill_tag"), "V3 skill_tag 应已迁移");
            assertTrue(tables.contains("course"), "V4 course 应已迁移");
            assertTrue(tables.contains("async_task"), "V5 async_task 应已迁移");
            assertTrue(tables.contains("prediction_model"), "V6 prediction_model 应已迁移");
            assertTrue(tables.contains("prediction_result"), "V6 prediction_result 应已迁移");
            assertTrue(tables.contains("model_evaluation"), "V6 model_evaluation 应已迁移");

            // INV-01 溯源三字段就位（skill_tag 与 prediction_result 均须具备）
            try (ResultSet rs = conn.getMetaData().getColumns(null, null, "skill_tag", "source_channel")) {
                assertTrue(rs.next(), "skill_tag 应有 source_channel 列（INV-01）");
            }
            try (ResultSet rs = conn.getMetaData().getColumns(null, null, "prediction_result", "source_channel")) {
                assertTrue(rs.next(), "prediction_result 应有 source_channel 列（INV-01/11）");
            }
            // INV-03：至少 1 条 enabled 预测模型
            try (java.sql.Statement st = conn.createStatement();
                 ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM prediction_model WHERE enabled=1")) {
                assertTrue(rs.next() && rs.getInt(1) >= 1, "至少 1 个 enabled 预测模型（INV-03）");
            }
        }
    }
}
