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
            assertTrue(tables.contains("course_update"), "V7 course_update 应已迁移");
            assertTrue(tables.contains("adjustment"), "V7 adjustment 应已迁移");
            assertTrue(tables.contains("report"), "V8.1 report 应已迁移");
            assertTrue(tables.contains("sys_user"), "V9 sys_user 应已迁移（M6 安全域）");
            assertTrue(tables.contains("sys_role"), "V9 sys_role 应已迁移（M6 RBAC）");
            assertTrue(tables.contains("audit_log"), "V9 audit_log 应已迁移（M6 审计）");
            assertTrue(tables.contains("sensitive_review"), "V9 sensitive_review 应已迁移（M6 双人复核）");

            // INV-12 报告三格式 + 来源链路字段就位
            try (ResultSet rs = conn.getMetaData().getColumns(null, null, "report", "formats")) {
                assertTrue(rs.next(), "report 应有 formats 列（INV-12 三格式）");
            }
            try (ResultSet rs = conn.getMetaData().getColumns(null, null, "report", "source_ref")) {
                assertTrue(rs.next(), "report 应有 source_ref 列（INV-11 可追溯）");
            }

            // INV-11 调整建议来源链路字段就位
            try (ResultSet rs = conn.getMetaData().getColumns(null, null, "adjustment", "source_refs")) {
                assertTrue(rs.next(), "adjustment 应有 source_refs 列（INV-11）");
            }
            // INV-10 更新建议审批状态字段就位
            try (ResultSet rs = conn.getMetaData().getColumns(null, null, "course_update", "status")) {
                assertTrue(rs.next(), "course_update 应有 status 列（INV-10）");
            }
            // AC-17/INV-05：至少 1 套 ACTIVE 课程体系（V8 基线）
            try (java.sql.Statement st = conn.createStatement();
                 ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM course WHERE status='ACTIVE'")) {
                assertTrue(rs.next() && rs.getInt(1) >= 1, "至少 1 套 ACTIVE 课程体系（AC-17/INV-05）");
            }
            // AC-19：项目案例覆盖软件工程全环节（V8 基线）
            try (java.sql.Statement st = conn.createStatement();
                 ResultSet rs = st.executeQuery("SELECT COUNT(DISTINCT phase) FROM project_case")) {
                assertTrue(rs.next() && rs.getInt(1) >= 6, "项目案例覆盖 6 个软件工程环节（AC-19）");
            }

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
