-- ADR-05：向量存储表（MySQL BLOB + Java 相似度检索）。
-- 编号约定：本表占用 V2；M1 业务主题表迁移请使用 V3 及以后（T-009/T-010）。
-- 不建物理外键：tag_id 对应 M1 的 skill_tag.id，避免与 M1 迁移顺序耦合。
CREATE TABLE IF NOT EXISTS skill_embedding (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    tag_id        BIGINT       NOT NULL COMMENT '对应标签 ID（skill_tag.id）',
    model_version VARCHAR(64)  NOT NULL COMMENT 'embedding 模型版本，切换模型须重建',
    dim           INT          NOT NULL COMMENT '向量维度',
    embedding     LONGBLOB     NOT NULL COMMENT 'float 数组（小端字节序）',
    created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_tag (tag_id),
    KEY idx_model_version (model_version)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='技能标签向量表（ADR-05）';
