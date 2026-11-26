-- M0 基线迁移：仅建立 Flyway 版本链，业务表在 M1（T-009~T-011）按 AC 建表。
-- 禁止手工改库，所有 schema 变更经版本化迁移（ADR-10）。
CREATE TABLE IF NOT EXISTS schema_meta (
    meta_key   VARCHAR(64) NOT NULL COMMENT '键',
    meta_value VARCHAR(255) NOT NULL COMMENT '值',
    PRIMARY KEY (meta_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='schema 元数据';

INSERT INTO schema_meta (meta_key, meta_value) VALUES ('baseline_version', '1');
