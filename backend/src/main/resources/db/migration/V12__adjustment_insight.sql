-- =====================================================================
-- V12：专业调整建议补齐原型所需维度（类型 / 优先级 / 目标专业 / 数据依据）
--   原型"2027 级专业动态调整建议"需要区分 新增/调整/暂停 与 高/中/低 优先级，
--   并展示每条建议的数据依据；原表只有 suggestion 文本，无法支撑分类与排序。
--   新增列均可空，历史数据不受影响（存量建议仍按 DRAFT 展示）。
-- =====================================================================
ALTER TABLE adjustment
    ADD COLUMN change_type  VARCHAR(16)  NULL COMMENT '变更类型：ADD 新增 / MODIFY 调整 / SUSPEND 暂停' AFTER year,
    ADD COLUMN priority     VARCHAR(8)   NULL COMMENT '优先级：HIGH / MEDIUM / LOW（按需求规模确定性排序）' AFTER change_type,
    ADD COLUMN target_major VARCHAR(128) NULL COMMENT '影响专业或方向' AFTER priority,
    ADD COLUMN basis        VARCHAR(512) NULL COMMENT '数据依据（需求量/覆盖率等，INV-11 可追溯）' AFTER suggestion,
    ADD COLUMN confirmed_by VARCHAR(64)  NULL COMMENT '确认人账号（取自令牌 sub，避免前端传伪造 id）' AFTER status;
