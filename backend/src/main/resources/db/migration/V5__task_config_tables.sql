-- M1/M2 基础设施：异步任务域 + 配置与口径留痕域（async_task / biz_config / config_change_log）
-- 依据 db-design.md 5.7 / 5.8 设计，schema 事实来源为该文档，禁止手工改库（ADR-10）。
-- 不建物理外键：关联靠索引字段 + 应用层校验（与 V2 一致）。
-- 用途：async_task 支撑采集/抽取/预测/报告任务进度与失败上下文（REQ-20 / AC-28/29）；
--       biz_config + config_change_log 支撑 OPEN-07 可配置默认口径与调整留痕。

-- 1. async_task 异步任务【REQ-20】【AC-28/29】
CREATE TABLE IF NOT EXISTS async_task (
    id             BIGINT       NOT NULL AUTO_INCREMENT,
    task_type      VARCHAR(64)  NOT NULL COMMENT 'COLLECT / EXTRACT / PREDICT / REPORT',
    biz_key        VARCHAR(255) NOT NULL COMMENT '幂等键（如 数据源+日期、岗位ID+Prompt版本）',
    status         VARCHAR(32)  NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING / RUNNING / DONE / FAILED / DEAD_LETTER',
    progress       INT          NOT NULL DEFAULT 0 COMMENT '进度百分比（0~100，AC-28）',
    payload        JSON                  COMMENT '任务参数',
    error_context  TEXT                  COMMENT '失败上下文（AC-29，失败不静默丢失）',
    retry_count    INT          NOT NULL DEFAULT 0 COMMENT '重试次数（≤3，超限进死信）',
    created_at     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_task_type (task_type),
    KEY idx_status (status),
    UNIQUE KEY uk_biz_key (task_type, biz_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='异步任务【AC-28/29 进度与失败上下文】';

-- 2. biz_config 业务口径配置【OPEN-07】【REQ-07/10】【AC-11/14/15】
CREATE TABLE IF NOT EXISTS biz_config (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    config_key    VARCHAR(128) NOT NULL COMMENT '口径键（talent_demand.window / heat.time_weight / warning.threshold）',
    config_value  VARCHAR(512) NOT NULL COMMENT '当前口径值',
    description   VARCHAR(255)          COMMENT '说明',
    updated_by    BIGINT                COMMENT '更新人',
    created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_config_key (config_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='业务口径配置【可配置默认口径】';

-- 3. config_change_log 口径调整留痕【OPEN-07】【INV-11】
CREATE TABLE IF NOT EXISTS config_change_log (
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    config_key   VARCHAR(128) NOT NULL COMMENT '关联 biz_config.config_key',
    old_value    VARCHAR(512)          COMMENT '调整前值',
    new_value    VARCHAR(512) NOT NULL COMMENT '调整后值',
    changed_by   BIGINT       NOT NULL COMMENT '调整人（数据分析员等）',
    reason       VARCHAR(255)          COMMENT '调整原因',
    changed_at   DATETIME     NOT NULL COMMENT '调整时间',
    created_at   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_config_key (config_key),
    KEY idx_changed_at (changed_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='口径调整留痕【调整须留痕】';
