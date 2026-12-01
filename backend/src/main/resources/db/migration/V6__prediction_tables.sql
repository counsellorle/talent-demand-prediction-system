-- M3 预测域：prediction_model / prediction_result / model_evaluation
-- 依据 db-design.md 5.3 设计，schema 事实来源为该文档，禁止手工改库（ADR-10）。
-- 不建物理外键：关联靠索引字段 + 应用层校验（与 V2/V5 一致）。
-- 用途：prediction_result 为预测结果库（趋势/排行/预警，带溯源三字段 INV-01/11）；
--       model_evaluation 记录可追溯评估结论（AC-16 / OPEN-05 功能性判据）。

-- 1. prediction_model 预测模型定义【REQ-08】【INV-03 至少1个 enabled】
CREATE TABLE IF NOT EXISTS prediction_model (
    id             BIGINT       NOT NULL AUTO_INCREMENT,
    model_code     VARCHAR(64)  NOT NULL COMMENT '模型编码',
    model_name     VARCHAR(128) NOT NULL COMMENT '模型名称',
    model_version  VARCHAR(64)  NOT NULL COMMENT '模型版本',
    enabled        TINYINT      NOT NULL DEFAULT 1 COMMENT '是否启用',
    created_at     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_model_code (model_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='预测模型定义【INV-03】';

-- 初始化默认模型（INV-03：至少 1 条 enabled 记录）
INSERT INTO prediction_model(model_code, model_name, model_version, enabled)
SELECT 'DEFAULT_TREND_MODEL', '默认趋势预测模型', 'v1', 1
WHERE NOT EXISTS (SELECT 1 FROM prediction_model WHERE model_code = 'DEFAULT_TREND_MODEL');

-- 2. prediction_result 预测结果库【REQ-09/10】【AC-13/14/15】【INV-01/11】
CREATE TABLE IF NOT EXISTS prediction_result (
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    model_id        BIGINT       NOT NULL COMMENT '关联 prediction_model.id',
    model_version   VARCHAR(64)           COMMENT '生成时模型版本（可追溯）',
    dimension_type  VARCHAR(32)  NOT NULL COMMENT 'POSITION / SKILL / REGION / TIME',
    dimension_value VARCHAR(128)          COMMENT '维度取值',
    period          VARCHAR(32)           COMMENT '统计周期',
    trend           TEXT                  COMMENT '趋势结果 JSON',
    ranking         JSON                  COMMENT '排行结果 JSON',
    warning_level   VARCHAR(32)           COMMENT '预警等级（未配置阈值时为空，AC-15）',
    warning_basis   VARCHAR(255)          COMMENT '预警依据（可追溯，INV-11）',
    source_channel  VARCHAR(128) NOT NULL COMMENT '来源渠道（INV-01）',
    collected_at    DATETIME     NOT NULL COMMENT '数据采集时间（INV-01）',
    source_ref      VARCHAR(255) NOT NULL COMMENT '来源引用（INV-01）',
    generated_at    DATETIME     NOT NULL COMMENT '结果生成时间',
    created_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_model_id (model_id),
    KEY idx_dimension (dimension_type, dimension_value),
    KEY idx_period (period)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='预测结果库【趋势/排行/预警，INV-01/11】';

-- 3. model_evaluation 模型评估记录【REQ-11】【AC-16】【OPEN-05 功能性判据】
CREATE TABLE IF NOT EXISTS model_evaluation (
    id             BIGINT       NOT NULL AUTO_INCREMENT,
    model_id       BIGINT       NOT NULL COMMENT '关联 prediction_model.id',
    period         VARCHAR(32)           COMMENT '评估周期',
    result_summary TEXT                  COMMENT '评估结论（功能性判据，不设数值阈值）',
    metrics        JSON                  COMMENT '预留量化指标（本版为空，上线压测后补）',
    evaluated_by   BIGINT                COMMENT '评估人',
    evaluated_at   DATETIME     NOT NULL COMMENT '评估时间',
    created_at     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_model_id (model_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='模型评估记录【AC-16 可追溯】';
