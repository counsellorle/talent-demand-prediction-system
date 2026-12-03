-- 报告域 E【REQ-16】【INV-11/12】【AC-22】
-- 版本号说明：db-design 原规划 report=V8，但 M4 已新增 V8__curriculum_baseline.sql 占用 V8；
-- 采用 Flyway 语义版本 V8.1（介于 V8 与 V9 之间），保持 report 归属 V8 系列且不与 M6 的 V9 安全表冲突。
CREATE TABLE IF NOT EXISTS report (
    id            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    report_name   VARCHAR(255) NOT NULL COMMENT '报告名称',
    report_type   VARCHAR(64)  DEFAULT NULL COMMENT '报告类型（ANNUAL 年度调整报告等）',
    period        VARCHAR(32)  DEFAULT NULL COMMENT '报告周期（如 2026）',
    formats       JSON         NOT NULL COMMENT '导出格式（必须含 WORD/PDF/EXCEL 三种，INV-12）',
    file_urls     JSON         DEFAULT NULL COMMENT '生成文件地址（相对路径）',
    source_ref    TEXT         DEFAULT NULL COMMENT '来源链路（INV-11，可追溯到数据来源）',
    status        VARCHAR(32)  NOT NULL DEFAULT 'GENERATING' COMMENT 'GENERATING / DONE / FAILED',
    generated_by  BIGINT       DEFAULT NULL COMMENT '生成人',
    generated_at  DATETIME     DEFAULT NULL COMMENT '生成时间',
    fail_message  VARCHAR(512) DEFAULT NULL COMMENT '失败原因（失败显式，不输出损坏文件）',
    created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_period (period),
    KEY idx_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='分析报告（多格式导出记录，来源可追溯）';
